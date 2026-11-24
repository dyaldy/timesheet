# Timesheet App

Mini project: Timesheet application (see [docs/PRD.md](docs/PRD.md)).

Technical decisions live in [docs/decisions.md](docs/decisions.md); the system
architecture diagram is in [docs/architecture.md](docs/architecture.md).

> **Status:** Phases **P0** (skeleton & gates), **P1** (schema & seed), **P2** (authentication), **P3** (user management), **P4** (projects), **P5** (timesheet create & list) and **P6** (timesheet detail, edit & delete) are in place and verified. P0: backend and frontend scaffolded, `/actuator/health` is `UP`, the OpenAPI endpoints render, CORS is configured. P1: Flyway `V1` (schema) + `V2` (seed) apply cleanly to an **empty** PostgreSQL 17 database, the app starts with `ddl-auto: validate`, and the frontend has the single API client (`frontend/src/api/client.ts`) that later phases build on. P2: `POST /api/auth/login`, `POST /api/auth/logout` (204) and `GET /api/me` on a server-side session — a User signs in, an unauthenticated visitor is sent to the login page, a wrong password / unknown email / inactive account all get the same 401, and a deactivated account loses access on its next request (FR-AUTH-01/02, AT-01). P3: admin-only `GET /api/users`, `POST /api/users` (201) and `PATCH /api/users/{id}` (name/role/status only, 409 on a duplicate email) plus the admin users screen (list, create, change role, activate/deactivate) — a User gets 403 from the API and never sees the screen (FR-USER-01/02, AT-02). P4: authenticated `GET /api/projects` returns only the **active** seed projects (APOLLO, INTERNAL — the inactive LEGACY is excluded), exposed as `id`/`code`/`name`, with the `ProjectSelect` component the timesheet screen uses (PRD §4, FR-TIME-01). P5: `POST /api/timesheets` (201, owner taken from the session, never the body) and `GET /api/timesheets` with pagination plus date-range and project filters, always scoped to the caller; the duration rule (a positive whole number of minutes — never empty, 0, negative or fractional) is enforced at the DTO, in the service **and** by a DB CHECK, and the frontend has the new-entry form with per-field errors and the filterable, paginated list (FR-TIME-01/02, AT-03 create/read half). P6: `GET /api/timesheets/{id}` (owner or Admin reads, each row carrying an `editable` flag), `PUT /api/timesheets/{id}` and `DELETE /api/timesheets/{id}` (204) — both **owner only**, same duration rules on update — plus the detail screen with edit form and a two-step delete confirmation; a User sees 404 for another user's entry while an Admin reads it but gets 403 on a write (the 2026-11-24 decision), and the UI hides the controls when `editable` is false (FR-TIME-02/03/04, AT-03 update/delete half, AT-04). P7: `GET /api/reports/timesheets` computes `SUM(duration_minutes)` over the rows matching the filters **and** the caller's permissions — an inclusive date range, a `projectId`, and an admin-only `userId` filter — returning the entry count plus the total in minutes and in hh:mm; a reversed range is 400, an empty result is a 200 with totals of 0 (never 404 or 503), a User sees only their own totals and gets 403 if they ask for another user's, and the report screen shows the totals with the user filter visible only to an Admin (FR-REPORT-01/02, AT-05). P8: the OpenAPI contract is confirmed against PRD §5, this README together with `docs/decisions.md` and `PROMPT_LOG.md` is finalised, and **AT-01..AT-05 and AT-10 have been executed** with the real output recorded below (AT-10 is the fresh-database run). That completes the build order in the plan. **P9 (the optional CDC phase) is now implemented** — the CDC/MongoDB work the rules said not to start until asked: a Python worker (`cdc/`) mirrors committed timesheet changes from PostgreSQL into MongoDB through logical decoding + wal2json, the report endpoint can be switched to read the projection with `REPORT_SOURCE=mongo` (same response shape and access rules), and it returns 503 while the projection is unavailable or its initial load is unfinished. AT-06..AT-09 were executed against the local containers; the recorded output is in [CDC projection](#cdc-projection-prd-8-p9). Nothing below is claimed to run until it does.

## Stack

| Component | Version | How to verify |
| --- | --- | --- |
| Backend framework | Spring Boot **4.1.2** | `cd backend` → `.\mvnw.cmd help:evaluate -Dexpression=project.parent.version -q -DforceStdout` |
| JDK | Temurin **25** (LTS) — local install is 25.0.5 | `java -version` |
| Build tool | Maven via **wrapper** (`mvnw.cmd`); `mvn` is not on PATH | `cd backend` → `.\mvnw.cmd -v` |
| Database | PostgreSQL **17** — local dev (Docker) and integration tests pin the same major | `docker compose up -d`; compare [docker-compose.yml](docker-compose.yml) with `TestcontainersConfiguration.java` |
| Persistence / migrations | Spring Data JPA + Flyway `spring-boot-starter-flyway` (`ddl-auto: validate`); migrations `V1__init.sql` (schema) and `V2__seed.sql` applied | `cd backend` → `.\mvnw.cmd dependency:tree -Dincludes=org.flywaydb` |
| API documentation | springdoc-openapi `springdoc-openapi-starter-webmvc-ui` **3.2.0** | `cd backend` → `.\mvnw.cmd dependency:tree -Dincludes=org.springdoc` |
| Integration tests | Testcontainers **2.x** (`testcontainers-postgresql`) — requires Docker | `docker -v` (local install is 29.9.2; Testcontainers 1.x is incompatible with Docker 29) |
| Frontend | React + TypeScript (strict) on Vite | `node -v`, `npm view vite version` |
| Node / npm | Node 26.13.0 / npm 11.20.0 | `node -v` ; `npm -v` |

Backend and frontend versions are pinned in `backend/pom.xml` and `frontend/package.json`. To list everything the backend actually resolved:

```
cd backend
.\mvnw.cmd dependency:tree
```

To see what is outdated later: `.\mvnw.cmd versions:display-dependency-updates`.

## Layout

```
timesheet/
├─ backend/     Spring Boot app (pom.xml, mvnw, mvnw.cmd, src/)
├─ frontend/    Vite + React + TypeScript app
├─ cdc/         CDC worker (Python) — PG → MongoDB projection (PRD §8, P9)
├─ docs/        PRD.md, decisions.md, architecture.md
├─ README.md
└─ PROMPT_LOG.md
```

Backend package structure: `com.example.timesheet.api` (presentation) / `.service` (logic, permissions, transactions) / `.persistence` (entities, repositories).

Frontend structure: `src/api` (the API client and shared wire types) / `src/features/<feature>` (auth, users, projects, timesheets, reports) / `src/components` (the app shell) / `src/router.tsx` (the route table).

## Configuration

All configuration comes from environment variables. Copy the example file and fill in local values:

```
cp backend/.env.example backend/.env      # .env is git-ignored; never commit real credentials
```

The backend reads the variables listed in `backend/.env.example`; each has a local
default in `application.yml`, so the app starts without them:

| Variable | Purpose |
| --- | --- |
| `SPRING_DATASOURCE_URL` | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/timesheet` |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | Database credentials |
| `SERVER_PORT` | Backend port (default `8080`) |
| `SESSION_TIMEOUT` | Server-side session idle timeout, Spring duration format (default `30m`) |
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed to call the API with credentials (default `http://localhost:5173`) |
| `REPORT_SOURCE` | Which store the report reads: `postgres` (default) or `mongo` (the CDC projection, PRD §8) |
| `MONGO_URI`, `CDC_MONGO_DATABASE`, `CDC_PROJECTION_COLLECTION`, `CDC_CHECKPOINT_COLLECTION` | MongoDB connection for the `mongo` report source; the same names the CDC worker uses (`cdc/.env.example`) |

The frontend reads `VITE_API_BASE_URL` from `frontend/.env` (see `frontend/.env.example`).
Browser calls are cross-origin in development, so the backend has to allow the Vite
origin via `APP_CORS_ALLOWED_ORIGINS`; without it the page reports the missing config
rather than calling the API.

Every call to the backend goes through `frontend/src/api/client.ts`. It is the single
place that reads the base URL and that always sends `credentials: 'include'`, so the
session cookie travels with the request; it also echoes the `XSRF-TOKEN` cookie back in
the `X-XSRF-TOKEN` header on every non-GET request, which is what the backend's CSRF
protection requires; a failed response is turned into an `ApiError` carrying its HTTP
status for the caller to branch on.

## Setup

Prerequisites: JDK 25, Docker, Node 26+ (see the stack table above).

```
# 1. Start PostgreSQL 17 (local dev)
docker compose up -d

# 2. Start the backend on :8080 — Flyway applies V1 (schema) and V2 (seed) on startup
cd backend
.\mvnw.cmd spring-boot:run

# 3. Frontend dev server (separate shell)
cd frontend
npm install
npm run dev
```

Flyway runs automatically at startup — migrations are never applied by hand.
In Boot 4 this needs `spring-boot-starter-flyway`; adding only `flyway-core`
would silently stop migrating. `ddl-auto: validate` keeps Flyway the only
schema authority.

## API contract and data model

The API contract is generated from the code and served as OpenAPI 3.1 (PRD §5, §7.3):

| Where | URL |
| --- | --- |
| Machine-readable contract | `http://localhost:8080/v3/api-docs` |
| Swagger UI | `http://localhost:8080/swagger-ui/index.html` |

Endpoints — every one except login requires the server-side session:

| Method | Path | Who | Success |
| --- | --- | --- | --- |
| POST | `/api/auth/login` | anyone | 200 — the caller's own profile |
| POST | `/api/auth/logout` | signed in | 204 |
| GET | `/api/me` | signed in | 200 |
| GET | `/api/users` | Admin | 200 |
| POST | `/api/users` | Admin | 201 |
| PATCH | `/api/users/{id}` | Admin | 200 |
| GET | `/api/projects` | signed in | 200 — active projects only |
| GET | `/api/timesheets` | signed in | 200 — scoped to the caller |
| POST | `/api/timesheets` | signed in | 201 |
| GET | `/api/timesheets/{id}` | owner or Admin | 200 |
| PUT | `/api/timesheets/{id}` | owner | 200 |
| DELETE | `/api/timesheets/{id}` | owner | 204 |
| GET | `/api/reports/timesheets` | signed in | 200 |

Status codes: 200 read/login/update, 201 created, 204 delete/logout, 400 invalid
input, 401 unauthenticated, 403 forbidden, 404 not found, 409 duplicate email,
503 report data source unavailable or not ready. **503 is returned only by
`GET /api/reports/timesheets` when the report source is MongoDB**
(`REPORT_SOURCE=mongo`, PRD §8) **and either MongoDB cannot be read or the CDC
initial load has not finished**; the PostgreSQL source never returns it
(`docs/decisions.md`, 2026-11-24). See [CDC projection](#cdc-projection-prd-8-p9).

Data model (Flyway `V1__init.sql`; column names follow PRD §4):

| Table | Columns |
| --- | --- |
| `users` | `id`, `name`, `email` (unique), `password_hash`, `role` (`ADMIN`/`USER`), `active`, `created_at`, `updated_at` |
| `projects` | `id`, `code` (unique), `name`, `active`, `created_at` |
| `timesheets` | `id`, `user_id` → `users`, `project_id` → `projects`, `work_date`, `activity`, `duration_minutes` (> 0), `notes`, `created_at`, `updated_at` |

The `active` boolean is exposed as `status` = `ACTIVE`/`INACTIVE` on the wire; that
mapping lives in the DTO layer (decision of 2026-11-23, `docs/decisions.md`), so the
schema matches §4 verbatim and the wire format matches §5 verbatim. `password_hash`
is never returned.

## Session mechanism

Authentication uses a **server-side session** (`HttpSession`), so logging out or deactivating an account takes effect on the account's very next request (FR-AUTH-02). The concrete mechanism:

| Aspect | Value |
| --- | --- |
| Implementation | Spring Security 7.1 with the servlet `HttpSession`; the identity lives in the session, not in a client-held token |
| Session cookie | `JSESSIONID`, `HttpOnly`, `SameSite=Lax`; idle timeout `30m` (`SESSION_TIMEOUT`) |
| Session fixation | The session id is rotated at login (`ChangeSessionIdAuthenticationStrategy`), so a session id chosen before login cannot be reused afterwards |
| CSRF (SPA) | `csrf.spa()`: the backend writes a readable `XSRF-TOKEN` cookie and compares the `X-XSRF-TOKEN` header against it on every state-changing request (POST/PUT/PATCH/DELETE) |
| Login | `POST /api/auth/login` returns the caller's own profile; the session is created here and stored with `HttpSessionSecurityContextRepository` (Spring Security 6+ no longer persists the context by itself) |
| Logout | `POST /api/auth/logout` invalidates the session server-side and returns 204 |
| Deactivation | `CurrentUserProvider.requireCurrent()` re-reads `active` from the database on **every** request, so a user deactivated while signed in gets 401 on their next request |
| 401 / 403 | Requests that never reach a controller get the same `{"message": "..."}` body from the filter chain as the controllers produce: 401 unauthenticated, 403 forbidden |

Why a session and not a token: FR-AUTH-02 requires the server to be able to end access before the client's credential would expire, and a server-side session can be invalidated on the spot. This is the deciding factor behind the framework choice — see [docs/decisions.md](docs/decisions.md).

In development the SPA (`:5173`) and the API (`:8080`) are the same *site* (`localhost`), so the session cookie and the `XSRF-TOKEN` cookie travel between them; the CSRF cookie is readable from JavaScript only because the backend deliberately does not mark it `HttpOnly`.

## Seed accounts

Fictional data only, defined in `V2__seed.sql`. All three accounts share the
local-development password `Password123!`; the `password_hash` values in the
seed are real BCrypt hashes (strength 10, `$2a$`) for that password.

| Email | Role | Status |
| --- | --- | --- |
| `admin@example.com` | ADMIN | active |
| `budi@example.com` | USER | active |
| `siti@example.com` | USER | **inactive** — for the FR-AUTH-01 rejection path |

Seeded projects: `APOLLO` and `INTERNAL` (active), `LEGACY` (inactive, so the
"timesheets may only reference active projects" rule can be tested). No
timesheets are seeded — AT-05 expects the report to start at 0.

## Run

```
cd backend
.\mvnw.cmd spring-boot:run          # backend on http://localhost:8080

cd frontend
npm install
npm run dev                         # frontend dev server
```

Useful endpoints once running: `http://localhost:8080/actuator/health`, `http://localhost:8080/swagger-ui/index.html`, `http://localhost:8080/v3/api-docs`.

## Test

```
cd backend
.\mvnw.cmd test                     # integration tests use Testcontainers; Docker must be running

cd frontend
npm run lint                        # oxlint
npm run build                       # tsc -b (strict) + vite build
```

Test names carry PRD IDs, e.g. `AT03_rejects_zero_duration`. The frontend has no test
runner yet: the plan pins `vitest` for the first frontend test, and no phase needs one,
because the PRD's tests (AT-01..AT-10) are API/end-to-end. AT-06..AT-09 additionally have
the scripted CDC runs in [CDC projection](#cdc-projection-prd-8-p9).

Integration tests need Docker running. In a restricted sandbox, Testcontainers' write of
`~/.testcontainers.properties` can make the command exit non-zero even though all tests
passed; running the same command in your own terminal is unaffected.

## Acceptance test results

Per PRD §6, with step / expected / actual / Pass-Fail recorded in Phase P8. AT-01, AT-02, AT-03, AT-04 and AT-05 are already covered by the automated backend suite:

| Test | PRD | Command | Result |
| --- | --- | --- | --- |
| AT-01 — authentication | FR-AUTH-01/02, §6 AT-01 | `cd backend` → `.\mvnw.cmd test` | **Pass** — `com.example.timesheet.AT01AuthTest` (9 tests): `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0` |
| AT-02 — user management | FR-USER-01/02, §6 AT-02 | `cd backend` → `.\mvnw.cmd test` | **Pass** — `com.example.timesheet.AT02UserAdminTest` (12 tests): `Tests run: 12, Failures: 0, Errors: 0, Skipped: 0` |
| AT-03 — timesheet duration (create, list, update, delete) | FR-TIME-01/02/03/04, §6 AT-03 | `cd backend` → `.\mvnw.cmd test` | **Pass** — `com.example.timesheet.AT03TimesheetDurationTest` (22 tests): `Tests run: 22, Failures: 0, Errors: 0, Skipped: 0` |
| AT-04 — ownership and admin read-only | FR-TIME-02/03/04, FR-REPORT-02, §6 AT-04 | `cd backend` → `.\mvnw.cmd test` | **Pass** — `com.example.timesheet.AT04AuthorizationTest` (5 tests): `Tests run: 5, Failures: 0, Errors: 0, Skipped: 0` |
| AT-05 — report totals | FR-REPORT-01/02, §6 AT-05 | `cd backend` → `.\mvnw.cmd test` | **Pass** — `com.example.timesheet.AT05ReportTest` (8 tests): `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` |
| AT-10 — setup & documentation | §6 AT-10, PRD §7 | `docker compose up -d` → `cd backend` → `.\mvnw.cmd spring-boot:run` → `.\mvnw.cmd test` | **Pass** — a fresh empty database migrated `1 - init` → `2 - seed` (`Successfully applied 2 migrations ... now at version v2`), the app started with `ddl-auto: validate`, the seed held 3 users / 3 projects / 0 timesheets, and the full suite was `Tests run: 59, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`. Step / expected / actual table below. |

`AT01AuthTest` drives the real filter chain over HTTP — session and CSRF included, no test-only bypass — and asserts:

- an active account signs in and gets back only its own profile, never a `password_hash`;
- `GET /api/me` without a session → 401;
- wrong password, unknown email and an inactive account → the **same** 401 body (FR-AUTH-01, and the inactive-account decision in `docs/decisions.md`);
- a login without a CSRF token → 403;
- a structurally invalid login body → 400;
- `POST /api/auth/logout` → 204 and the server-side session is genuinely invalidated;
- an account deactivated while signed in → 401 on its very next request (FR-AUTH-02).

`AT02UserAdminTest` drives the same real filter chain and asserts (FR-USER-01/02):

- an admin lists every account, and no response ever carries a `password_hash`;
- `POST /api/users` → 201, and the new account's email is stored lower-cased;
- creating a second account with the same email differing only in letter case → 409;
- `PATCH /api/users/{id}` changes name / role / status and **ignores** `email` and `password` even when the body supplies them;
- patching an unknown id → 404;
- deactivating an account keeps its row (accounts are deactivated, never deleted);
- a non-admin (role `USER`) calling any `/api/users` route → 403; an anonymous caller → 401; a structurally invalid body or an unknown role value → 400;
- an admin deactivating their own account → 403, and a change that would remove the last active admin → 403 (the two P3 safety guards in `docs/decisions.md`).

`AT03TimesheetDurationTest` drives the same real filter chain and asserts (FR-TIME-01/02/03/04, AT-03):

- `POST /api/timesheets` → 201 and the entry is owned by the session's user, while a `userId` in the body is ignored;
- a duration of 90 is accepted; an empty, 0, negative or fractional duration → 400 (the rule is enforced at the DTO, in the service, and by the DB CHECK);
- an unknown or inactive project → 400 (timesheets may only reference active projects);
- `GET /api/timesheets` returns only the caller's own entries — a second User, and an Admin, see nothing of the first user's;
- the period filter is inclusive, the project filter narrows the list, results are newest-first, and `page`/`size` paginate;
- a reversed range (`dateFrom` after `dateTo`) and an out-of-range page size → 400; an unauthenticated call → 401;
- `GET /api/timesheets/{id}` → 200 for an owned entry, with `editable: true`;
- `PUT /api/timesheets/{id}` → 200 and the row genuinely changes date, project, activity, duration and notes; the same duration rules are re-enforced on update (empty / 0 / negative / fractional → 400, an inactive project → 400);
- `DELETE /api/timesheets/{id}` → 204 and the row is gone on the next read.

`AT04AuthorizationTest` drives the same real filter chain and asserts the 2026-11-24 decision table (FR-TIME-02/03/04, FR-REPORT-02, AT-04):

- a User reads their **own** entry (200, `editable: true`);
- a User reaching **another user's** entry gets **404** — on `GET`, `PUT` and `DELETE` alike — so the endpoint is not an existence oracle;
- an Admin reads another user's entry (200, `editable: false`) but `PUT`/`DELETE` → **403** with `TimesheetService.MODIFY_MESSAGE` (Admin may read, never write);
- an unknown id → 404 for both roles;
- the detail API without a session → 401.

`AT05ReportTest` drives the same real filter chain and asserts (FR-REPORT-01/02, AT-05):

- `GET /api/reports/timesheets` follows the PRD §6.1 walkthrough — create 90 and 30 minutes (total 120 = `2:00`), update the first to 60 (total 90 = `1:30`), delete the second (total 60 = `1:00`) — so the running total reflects each write at once, and each per-(user, project) row agrees with the grand total;
- the date range is **inclusive** on both ends (an entry on `date_from` and one on `date_to` are both counted), and a reversed range → 400;
- an empty result → **200** with `totalMinutes: 0`, `totalHoursMinutes: "0:00"` and an empty `items` list — not 404 and not 503 (the 2026-11-24 decision in `docs/decisions.md`);
- a User sees **only their own** rows, even with no user filter;
- a User passing another user's `userId` → **403** (`ReportService.USER_FILTER_MESSAGE`); an Admin may filter by user;
- the report endpoint without a session → 401.

### AT-10 — fresh setup walkthrough

Run in P8 exactly as the README instructs, starting from a database with no schema
(a scratch database in the same PostgreSQL 17 container, so the dev database was left
untouched). Step / expected / actual / Pass-Fail, per PRD §6:

| Step | Expected | Actual | Pass |
| --- | --- | --- | --- |
| `docker compose up -d` | a healthy PostgreSQL 17 | `timesheet-postgres  postgres:17  Up (healthy)` | Pass |
| Point the app at an empty database | Flyway reports an empty schema | `Current version of schema "public": << Empty Schema >>` | Pass |
| `.\mvnw.cmd spring-boot:run` | `V1` then `V2` apply | `Successfully validated 2 migrations` → `Migrating schema "public" to version "1 - init"` → `"2 - seed"` → `Successfully applied 2 migrations to schema "public", now at version v2` | Pass |
| Hibernate `ddl-auto: validate` | no validation error | `Hibernate ORM core version 7.4.13.Final`; `Started TimesheetApplication in 6.131 seconds`; `Tomcat started on port 8080` | Pass |
| Inspect the seed | 3 users (siti inactive), 3 projects (LEGACY inactive), 0 timesheets | `admin/budi active, siti inactive`; `APOLLO, INTERNAL active, LEGACY inactive`; `timesheets = 0` | Pass |
| `.\mvnw.cmd test` | all tests green | `Tests run: 59, Failures: 0, Errors: 0, Skipped: 0`; `BUILD SUCCESS` | Pass |
| `npm install` → `npm run lint` → `npm run build` | clean lint and build | `Found 0 warnings and 0 errors.`; `tsc -b` (strict) + `vite build` → `✓ built` | Pass |

The same walkthrough was also exercised over HTTP against the running app (the AT
scenarios "through the UI as well as via HTTP"): an unauthenticated call → 401, a
login without a CSRF token → 403, a wrong password → 401 with the generic message, the
admin login → 200 with only its own profile, `GET /api/projects` → the two active
projects, `POST` a 0-minute entry → 400, `POST` a 90-minute entry → 201, the report →
200 with the running totals, logout → 204, and the session gone on the next request →
401. The frontend routes (`/timesheets`, `/reports`, `/users`) are the same calls made
by that UI.

Final full-suite run at P8 (all classes, the command the README documents):
`Tests run: 59, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` — per class:
`AT01AuthTest` 9, `AT02UserAdminTest` 12, `AT03TimesheetDurationTest` 22,
`AT04AuthorizationTest` 5, `AT05ReportTest` 8, `ProjectApiTest` 2,
`TimesheetApplicationTests` 1.

## CDC projection (PRD §8, P9)

PRD §8 is optional and the rules say not to start it until asked; this was built on
request ("start p9"). A Python worker mirrors **committed** timesheet changes from
PostgreSQL into a MongoDB collection, so the report endpoint can be answered from
either store with the **same response schema and the same access rules** (FR-CDC-04,
AT-09).

### How it works

- The worker (`cdc/`) creates a logical replication slot on PostgreSQL (the compose
  instance runs with `wal_level=logical`) and consumes committed changes in
  **wal2json** format. psycopg 3 has no replication-protocol client, so the changes are
  decoded through SQL functions (`pg_logical_slot_peek_changes`, `pg_replication_slot_advance`)
  — see `cdc/cdc_worker/source.py`.
- The step order is **peek → apply to MongoDB → advance the slot → save the checkpoint**
  (`cdc_worker/pipeline.py`), so a crash at any point replays. Because the mirror is keyed
  on the source `timesheets.id` (`_id`) with `replace_one(..., upsert=True)` / `delete_one`,
  a replay is idempotent: it neither duplicates a row nor changes the final result
  (FR-CDC-03, AT-07/AT-08).
- The projection copies the timesheet's own columns only: `_id` = `timesheets.id`, plus
  `user_id`, `project_id`, `work_date` (`YYYY-MM-DD`), `activity`, `duration_minutes`,
  `notes`, `event_lsn`, `synced_at`. User and project **names** are read from PostgreSQL
  on demand, which PRD §8 explicitly allows.
- The worker also keeps one `cdc_checkpoint` document (`_id = timesheet_projection`) whose
  `snapshot_done` flag records whether the initial load finished; the report's readiness
  probe reads it (FR-CDC-04).
- Only timesheet data is streamed (`add-tables=public.timesheets`). No credential or
  session data is projected, and `Config.describe()` never prints the password.

### Layout

```
cdc/
├─ cdc_worker/      the worker package
│  ├─ __main__.py   CLI: --once, --reset, --status, -v, --version
│  ├─ config.py     Config.from_env(); describe() (no password)
│  ├─ source.py     PostgresSource: slot create/peek/advance, wal2json decode, snapshot
│  ├─ projection.py ProjectionWriter: idempotent upsert/delete into timesheet_projection
│  ├─ checkpoint.py CheckpointStore: last LSN, phase, snapshot_done
│  └─ pipeline.py   peek → apply → advance → checkpoint; initial_load(); run_forever()
├─ scripts/         the AT-06..AT-09 scenario runs (below)
├─ requirements.txt psycopg 3.3.9 + pymongo 4.20.1 (verified on Python 3.15)
└─ .env.example     fictional values; every name has a default in config.py
```

### Run it

```
# 1. PostgreSQL (wal_level=logical) + MongoDB 7
docker compose up -d

# 2. the worker's own dependencies
cd cdc
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt

# 3. follow the stream until Ctrl-C
.\.venv\Scripts\python.exe -m cdc_worker

# one pass and exit (drop the slot, empty the mirror, then load): useful in a script
.\.venv\Scripts\python.exe -m cdc_worker --reset --once

# what the worker has recorded, and how big the mirror is
.\.venv\Scripts\python.exe -m cdc_worker --status
```

Configuration comes from the environment (`cdc/.env.example`): `PGHOST` / `PGPORT` /
`PGDATABASE` / `PGUSER` / `PGPASSWORD`, `MONGO_URI`, `CDC_MONGO_DATABASE`,
`CDC_PROJECTION_COLLECTION` (default `timesheet_projection`),
`CDC_CHECKPOINT_COLLECTION` (default `cdc_checkpoint`), `CDC_SLOT_NAME` (default
`timesheet_cdc`), `CDC_POLL_INTERVAL_SECONDS`, `CDC_BATCH_SIZE`. Every name has a
default, so the worker runs against the compose lab with no environment at all.

### Switch the report source (PRD §9)

The backend picks the report source from **one variable**:

```
REPORT_SOURCE=postgres   # default — SUM(duration_minutes) over the timesheets table
REPORT_SOURCE=mongo      # the CDC projection, read from MongoDB
```

`ReportService` and the response DTO are unchanged; only the `ReportSource`
implementation differs (`app.report.source`, `@ConditionalOnProperty`). The permissions
are identical either way — a User still sees only their own rows and still gets 403 for
a foreign `userId` (FR-REPORT-02) — because the scope is decided in the service layer and
merely passed to the source. The MongoDB connection is read from the same variables the
worker uses (`MONGO_URI`, `CDC_MONGO_DATABASE`, `CDC_PROJECTION_COLLECTION`,
`CDC_CHECKPOINT_COLLECTION`); note the Boot 4 property name is `spring.mongodb.uri`, not
`spring.data.mongodb.uri` — the old prefix is ignored at runtime.

To watch the switch by hand:

```
# a. fill the mirror
cd cdc
.\.venv\Scripts\python.exe -m cdc_worker --reset --once

# b. start the backend on the MongoDB source, then open the report screen / call the API
$env:REPORT_SOURCE = "mongo"
cd ..\backend
.\mvnw.cmd spring-boot:run

# c. re-run with the default and the totals must be identical
```

`GET /api/reports/timesheets` returns **503** while the source is MongoDB and either
MongoDB cannot be read **or** `snapshot_done` is absent/false (the initial load has not
finished), so a partially filled mirror is never served as though its totals were
complete. Once the load has finished, an empty mirror is a normal 200 with totals of 0
(FR-REPORT-01).

### Acceptance test results — AT-06..AT-09

Run from `cdc/` with both containers up, e.g. `docker compose up -d` then
`.\.venv\Scripts\python.exe scripts\at06_initial_load_with_changes.py`. Each script
computes PASS/FAIL per step instead of asserting by hand; the output below is the real
terminal output from this machine. Ids and LSNs (`_id=42`, `0/22A0250`, …) differ per run;
the step descriptions and the comparisons do not. The backend suite also covers the
endpoint half: `AT09MongoReportTest` (6 tests) and `AT09MongoReportUnavailableTest`
(1 test).

| Test | PRD | Result |
| --- | --- | --- |
| AT-06 — initial load while the data changes | FR-CDC-01/02, §6 AT-06 | **Pass** — `AT-06: ALL STEPS PASSED` (steps 1–7) |
| AT-07 — stop MongoDB, change, restart | FR-CDC-03, §6 AT-07 | **Pass** — `AT-07: ALL STEPS PASSED` (steps 1–10) |
| AT-08 — repeat an event after the write succeeded but the checkpoint was not saved | FR-CDC-03, §6 AT-08 | **Pass** — `AT-08: ALL STEPS PASSED` (steps 1–8) |
| AT-09 — compare both recaps, same filters and account | FR-CDC-04, §6 AT-09 | **Pass** — `AT-09: ALL STEPS PASSED` (steps 1–4) |

**AT-06 — the snapshot and the stream overlap (FR-CDC-01/02).** The slot is created
**before** the snapshot; a change committed while the snapshot runs is delivered by the
stream and must win over (or beyond) the snapshot's copy. A paused test double makes the
window deterministic.

| Step | Expected | Actual | Pass |
| --- | --- | --- | --- |
| 1 the snapshot copied the two rows that existed when it started | 2 | 2 | Pass |
| 2 the stream delivered the INSERT, UPDATE and DELETE committed during the snapshot | 3 | 3 | Pass |
| 3 the projection holds the same ids as PostgreSQL | `[42, 44]` | `[42, 44]` | Pass |
| 4 the INSERT committed during the snapshot is present | `True` | `True` | Pass |
| 5 the UPDATE committed during the snapshot won over the snapshot's copy | `('AT-06 updated during snapshot', 75)` | `('AT-06 updated during snapshot', 75)` | Pass |
| 6 the DELETE committed during the snapshot removed the row from both stores | `(False, False)` | `(False, False)` | Pass |
| 7 the rolled-back INSERT reached neither store | `(0, 0)` | `(0, 0)` | Pass |

**AT-07 — a real MongoDB outage (FR-CDC-03).** `docker stop timesheet-mongo`, commit a
change, show the drain fails and the slot does not advance, `docker start`, then show the
missed change is applied exactly once.

| Step | Expected | Actual | Pass |
| --- | --- | --- | --- |
| 1 projection matches PostgreSQL before the outage | `()` | `()` | Pass |
| 2 MongoDB is stopped | `'exited'` | `'exited'` | Pass |
| 3 the drain fails while MongoDB is down | `True` | `True` | Pass |
| 4 the slot did not advance, so the change is still pending | `'0/22A0250'` | `'0/22A0250'` | Pass |
| 5 the pending change is still sitting in the slot | `1` | `1` | Pass |
| 6 MongoDB is healthy again | `'healthy'` | `'healthy'` | Pass |
| 7 the missed change is applied on the next run | `1` | `1` | Pass |
| 8 the projection is complete and free of duplicates | `((47, 2, 1, '2034-06-10', 'AT-07 inserted while MongoDB down', 120, 'at07'),)` | same | Pass |
| 9 exactly one document per source row (no duplicates) | `1` | `1` | Pass |
| 10 the row created during the outage is present, unchanged | `120` | `120` | Pass |

**AT-08 — replay of a write whose checkpoint was not saved (FR-CDC-03).** The batch is
applied to MongoDB by hand **without** advancing the slot, so the real worker replays it;
the batch is an UPDATE followed by a DELETE of the same row, and the order must be kept.

| Step | Expected | Actual | Pass |
| --- | --- | --- | --- |
| 1 the row is projected before the replay window | `30` | `30` | Pass |
| 2 the batch applied to MongoDB: the row is gone | `False` | `False` | Pass |
| 3 the pending batch is an UPDATE then a DELETE | `['U', 'D']` | `['U', 'D']` | Pass |
| 4 the slot was NOT advanced, so the batch will be replayed | `'0/22A51F8'` | `'0/22A51F8'` | Pass |
| 5 the worker replayed exactly the pending batch | `2` | `2` | Pass |
| 6 the replay reproduced the same projection (no change to the result) | `()` | `()` | Pass |
| 7 the row is still deleted after the replay (update-then-delete order kept) | `False` | `False` | Pass |
| 8 the projection is still a complete, duplicate-free mirror of PostgreSQL | `()` | `()` | Pass |

**AT-09 — the two recaps agree (FR-CDC-04).** The FR-REPORT-01 aggregation is run over
both stores with the same filters and account; each cell is `(userId, userName, projectId,
projectCode, projectName, entryCount, totalMinutes)`.

| Step | Expected | Actual | Pass |
| --- | --- | --- | --- |
| 1 the compared period holds report rows | `True` | `True` | Pass |
| 2 Admin, whole period | `[(1, 'Admin Demo', 1, 'APOLLO', 'Apollo Redesign', 1, 120), (2, 'Budi Santoso', 1, 'APOLLO', 'Apollo Redesign', 3, 210)]` | identical | Pass |
| 3 User Budi (id 2), whole period | `[(2, 'Budi Santoso', 1, 'APOLLO', 'Apollo Redesign', 3, 210)]` | identical | Pass |
| 4 Admin, project Apollo (id 1) only | `[(1, 'Admin Demo', 1, 'APOLLO', 'Apollo Redesign', 1, 120), (2, 'Budi Santoso', 1, 'APOLLO', 'Apollo Redesign', 3, 210)]` | identical | Pass |

Full-suite run with the CDC tests included (`cd backend` → `.\mvnw.cmd test`):
`Tests run: 66, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` — per class
`AT01AuthTest` 9, `AT02UserAdminTest` 12, `AT03TimesheetDurationTest` 22,
`AT04AuthorizationTest` 5, `AT05ReportTest` 8, `AT09MongoReportTest` 6,
`AT09MongoReportUnavailableTest` 1, `ProjectApiTest` 2, `TimesheetApplicationTests` 1.
