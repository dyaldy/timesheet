# System architecture

This document describes the running system as it exists in the source tree
(`backend/`, `frontend/`, `cdc/`) and the local infrastructure in
`docker-compose.yml`. Every element named below is a real class, module or
process in the repository; see "Assumptions" at the end for the inferences that
could not be confirmed from the code alone.

## Full-system flowchart

```mermaid
flowchart TB
    subgraph FE["React Frontend — Vite + TS · frontend/src"]
        direction TB
        FE_UI["Pages & shell<br/>AppShell · LandingPage · LoginPage · DashboardPage<br/>TimesheetListPage · TimesheetDetailPage · TimesheetForm<br/>ReportPage · UserListPage · UserCreateForm · ProjectSelect"]
        FE_GUARD["RequireAuth · RequireRole · SessionProvider"]
        FE_HTTP["HTTP access<br/>api/client.ts · api/types.ts · features/*/api.ts"]
    end

    subgraph API["Presentation / API — com.example.timesheet.api"]
        direction TB
        Security["SecurityConfig · SecurityFilterChain"]
        TsCtrl["TimesheetController"]
        RepCtrl["ReportController"]
        AuthCtrl["AuthController"]
        UserCtrl["UserController"]
        ProjCtrl["ProjectController"]
        ErrH["GlobalExceptionHandler · @RestControllerAdvice"]
    end

    subgraph SVC["Service / Logic — com.example.timesheet.service"]
        direction TB
        TsSvc["TimesheetService"]
        RepSvc["ReportService"]
        AuthSvc["AuthService"]
        UserSvc["UserService"]
        ProjSvc["ProjectService"]
        CurUser["CurrentUserProvider"]
    end

    subgraph PER["Persistence — com.example.timesheet.persistence"]
        direction TB
        TsRepo["TimesheetRepository · JpaRepository"]
        UserRepo["UserRepository"]
        ProjRepo["ProjectRepository"]
        Ent["TimesheetEntity · UserEntity · ProjectEntity · Role"]
        subgraph RS["ReportSource (interface)"]
            PgRS["PostgresReportSource"]
            MgRS["MongoReportSource"]
        end
    end

    subgraph CDC["CDC worker — Python · cdc/cdc_worker (python -m cdc_worker)"]
        direction TB
        Main["__main__ · CLI: --once / --reset / --status"]
        Cfg["Config.from_env"]
        Pipe["CdcPipeline<br/>initial_load · drain_once · run_once · run_forever"]
        Src["PostgresSource<br/>wal2json slot: peek / advance / iter_snapshot"]
        Writ["ProjectionWriter<br/>idempotent upsert / delete"]
        Chk["CheckpointStore<br/>cdc_checkpoint document"]
    end

    PG[("PostgreSQL<br/>users · projects · timesheets<br/>wal_level=logical + wal2json")]
    MG[("MongoDB<br/>timesheet_projection · cdc_checkpoint")]

    FE_GUARD --- FE_UI
    FE_UI --> FE_HTTP
    FE_HTTP -->|"HTTP · session cookie · X-XSRF-TOKEN"| Security

    Security --> TsCtrl
    Security --> RepCtrl
    Security --> AuthCtrl
    Security --> UserCtrl
    Security --> ProjCtrl

    TsCtrl --> TsSvc
    RepCtrl --> RepSvc
    AuthCtrl --> AuthSvc
    UserCtrl --> UserSvc
    ProjCtrl --> ProjSvc
    TsSvc --> CurUser
    RepSvc --> CurUser
    UserSvc --> CurUser
    ProjSvc --> CurUser
    CurUser --> UserRepo

    TsSvc --> TsRepo
    TsSvc --> ProjRepo
    TsSvc --> UserRepo
    RepSvc --> PgRS
    RepSvc --> MgRS
    AuthSvc --> UserRepo
    UserSvc --> UserRepo
    ProjSvc --> ProjRepo
    TsRepo --> Ent
    UserRepo --> Ent
    ProjRepo --> Ent
    Ent --> PG

    PgRS --> TsRepo
    MgRS -->|"reads projection; names via UserRepo / ProjRepo"| MG
    MgRS --> UserRepo
    MgRS --> ProjRepo

    Src -->|"snapshot + logical replication slot"| PG
    Pipe --> Src
    Pipe --> Writ
    Pipe --> Chk
    Writ --> MG
    Chk --> MG
    Cfg --> Pipe
    Main --> Pipe

    TsSvc -.-> ErrH
    RepSvc -.-> ErrH
    ErrH -.->|"ApiErrorResponse (401/403/404/400/409/503)"| FE_HTTP
```

## Legend

- **React Frontend** (`frontend/src`): single-page app built with Vite, React and
  TypeScript. Route guards (`RequireAuth`, `RequireRole`) and the session
  (`SessionProvider`) sit around the pages. Every backend call goes through the
  shared client `api/client.ts`, which sends the session cookie
  (`credentials: 'include'`) and the `X-XSRF-TOKEN` header.
- **Presentation / API layer** (`com.example.timesheet.api`): the five
  `@RestController`s (`AuthController`, `UserController`, `ProjectController`,
  `TimesheetController`, `ReportController`), request/response DTOs, and
  `GlobalExceptionHandler`. `SecurityConfig`'s `SecurityFilterChain` runs in
  front of every controller. No business logic here.
- **Service / Logic layer** (`com.example.timesheet.service`): business rules,
  ownership and permission checks, transactions. Every service resolves the
  caller through `CurrentUserProvider` rather than trusting a request body.
- **Persistence layer** (`com.example.timesheet.persistence`): JPA entities and
  Spring Data repositories. `ReportSource` is the strategy interface: the
  default `PostgresReportSource` reads `TimesheetRepository`, and
  `MongoReportSource` (active when `REPORT_SOURCE=mongo`) reads the MongoDB
  projection and resolves names through `UserRepository` / `ProjectRepository`.
- **CDC worker** (`cdc/cdc_worker`, Python): a separate process. `PostgresSource`
  snapshots `timesheets` and follows a `wal2json` logical replication slot;
  `CdcPipeline` orchestrates snapshot-then-stream; `ProjectionWriter` writes
  idempotent documents into `timesheet_projection`; `CheckpointStore` records
  progress and initial-load status in a `cdc_checkpoint` document.
- **PostgreSQL**: the system of record (`users`, `projects`, `timesheets`),
  created and validated by Flyway. The local image
  (`timesheet-postgres-logical:17`) runs with `wal_level=logical` and the
  `wal2json` plugin so the CDC worker can read the write-ahead log.
- **MongoDB**: the optional CDC projection the report can read when
  `REPORT_SOURCE=mongo`; collections `timesheet_projection` and `cdc_checkpoint`.
- **Solid arrows**: data/control flow. **Dotted arrows**: error propagation.

## Assumptions

1. **Layer naming.** "Presentation/API", "Service/Logic" and "Persistence" come
   from `.trae/rules/project_rules.md`, not from annotations. The code confirms
   the three packages (`api`, `service`, `persistence`); the layer labels are
   the project's own wording.
2. **HTTP route binding.** Edges from the frontend to the controllers are
   inferred by matching the client path constants (e.g.
   `TIMESHEETS_PATH = '/api/timesheets'`) against the controllers'
   `@RequestMapping` values. The actual runtime wiring is not statically
   provable.
3. **SecurityConfig position.** The filter chain is shown in front of every
   controller because of its `authorizeHttpRequests(... anyRequest()
   .authenticated())` rule. The exact filter ordering is Spring Security's
   runtime behaviour and is not visible in application code.
4. **Error propagation.** The dotted `GlobalExceptionHandler → api/client.ts`
   edge represents an error body travelling back along the same reverse path.
   Mermaid has no "return" edge, so directionality is a simplification; success
   responses use the same reverse path (not drawn separately).
5. **CDC process relationship.** The worker is drawn as a peer of the Spring Boot
   application, not a child of it. The two processes share only the databases
   and a common set of environment-variable names (`cdc/.env.example`,
   `backend/.env.example`); nothing in the Java code invokes the worker.
6. **Readiness coupling.** `MongoReportSource` refuses to answer until the
   `snapshot_done` flag is set in the `cdc_checkpoint` document. The edge
   `CheckpointStore → MongoDB → MongoReportSource` encodes that contract; how
   often the worker writes the flag is a runtime detail.
7. **Deliberately omitted.** Test suites (`AT01`–`AT09`,
   `TestcontainersConfiguration`, `MongoTestcontainersConfiguration`),
   `PasswordEncoderConfig`, the `TimesheetApplication` bootstrap, individual DTO
   classes, `AuthenticatedUser`, the exception classes, `docker/postgres/
   Dockerfile` and the Flyway migrations are real but left out of the diagram for
   readability. The migrations are represented by the PostgreSQL node.
8. **Not reproduced.** No component, class, package or relationship is shown
   that is not present in the source tree; nothing was invented to fill a gap.
