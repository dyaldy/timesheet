# Backend Framework Decision & Build Plan (Spring Boot vs Quarkus)

> **Scope of this document:** analysis + decision + build plan only. **No code, no `pom.xml`, no Java files.**
> **Inputs:** [docs/PRD.md](file:///c:/dev/timesheet/docs/PRD.md), [.trae/rules/project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md).
> **Fixed constraints from the request:** Temurin 25 (LTS), Windows, Maven wrapper, backend only in scope for the comparison.
> **Revision note:** this replaces the earlier draft of this file. The earlier draft contained claims I have now verified to be wrong — see §3.1 "Corrections".

---

## 1. Summary

- Both stacks run on **JDK 25 today**, so the JDK is not the tie-breaker.
- **Recommendation: Spring Boot 4.1.2** (current release; see §3.1 — 4.1.3 is only a SNAPSHOT right now).
- The decisive reason is **one** requirement, not a list: [project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md) says *"Auth uses a server-side session"* and FR-AUTH-02 requires the backend to **reject the next request after deactivation**. Spring Security + servlet `HttpSession` is a real server-side session and can invalidate it server-side. Quarkus states in its own docs that it **does not support clustered HTTP sessions** and puts identity in an encrypted cookie instead — you would need to add `quarkus-undertow` to get a genuine `HttpSession`.
- Note what is **not** a reason: password hashing. Quarkus has a framework-provided bcrypt too (`BcryptUtil.bcryptHash`, `@Password(PasswordType.MCF)`). The earlier draft got this wrong.
- Build order is **interleaved per feature** (API + UI together, as requested), mapped to FR-AUTH → FR-USER → FR-TIME → FR-REPORT, ending with AT-01..AT-05 + AT-10.
- Every version below has an explicit verification command in §6, and the ones I could run on your machine were actually run.

---

## 2. Current State Analysis

The repository is greenfield: docs only, no backend, no frontend, no build file, no migration.

| Path | State |
| --- | --- |
| [docs/PRD.md](file:///c:/dev/timesheet/docs/PRD.md) | PRD v1.0. Covers FR-AUTH-01/02, FR-USER-01/02, FR-TIME-01..04, FR-REPORT-01/02, AT-01..05, AT-10. CDC (§8) is optional. |
| [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md) | Empty template — **this decision belongs here** once approved. |
| [README.md](file:///c:/dev/timesheet/README.md) | 3-line stub. Must later hold versions, setup, config, seed accounts, run/test commands (PRD §7.2, AT-10). |
| [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md) | Empty table (PRD §7.5). |
| [.trae/rules/project_rules.md](file:///c:/dev/timesheet/.trae/rules/project_rules.md) | 3-layer backend, server-side session, framework hashing, Flyway-only schema, tests named after PRD IDs. |

**Environment facts measured on this machine (not assumed):**

| Check | Command run | Result |
| --- | --- | --- |
| JDK | `java -version` | `openjdk 25.0.5 2026-10-20 LTS`, `Temurin-25.0.5+8` |
| Maven | `mvn -v` | **not on PATH** → the wrapper is required, as you said |
| Node / npm | `node -v` / `npm -v` | `v26.13.0` / `11.20.0` |
| Docker | `docker -v` | `29.9.2` |
| Git | `git --version` | `2.51.0.windows.1` |

The Docker version matters: Testcontainers **1.x** breaks against Docker Engine 29; Testcontainers **2.x** fixes it (see §6).

**Requirements that drive the decision (quoted from the PRD/rules):**
- §2 / §5: authz is re-checked on every request in the Service layer; owner = session user id, never from the body.
- §4: *"Gunakan library autentikasi framework untuk hashing password."*
- FR-AUTH-02: on logout **or deactivation**, the backend rejects the next request.
- §5: *"Dokumentasikan request dan response schema di OpenAPI."*
- §5: status-code map 400/401/403/404/409/503.

---

## 3. Comparison — the seven requested dimensions

| Dimension | Spring Boot 4.1.2 | Quarkus 3.33 LTS / 3.40 |
| --- | --- | --- |
| **Session auth** | Spring Security 7.1 + servlet `HttpSession` = a true server-side session (in-memory now, JDBC/Redis later). Sessions can be **invalidated server-side**, which is what FR-AUTH-02 and the "deactivated user loses access on the next request" rule want. Session-fixation + CSRF protection built in. Deciding factor. | Quarkus docs state plainly: *"Quarkus does not support clustered HTTP sessions. Instead, the authentication information is stored in an encrypted cookie."* Set via `quarkus.http.auth.session.encryption-key`. An encrypted cookie **cannot be revoked before it expires** (only by rotating the key), so FR-AUTH-02 needs an extra per-request DB check. A real `HttpSession` is available only by adding `quarkus-undertow` (a servlet layer), which undercuts the memory/footprint advantage that is Quarkus's whole pitch. |
| **Password hashing** | `BCryptPasswordEncoder` (or `DelegatingPasswordEncoder`) from `spring-security-crypto`; `PasswordEncoder` is a normal injected bean. | Also framework-provided: `io.quarkus.elytron.security.common.BcryptUtil.bcryptHash(...)`, and with `quarkus-security-jpa`, `@Password(PasswordType.MCF)` stores bcrypt in Modular Crypt Format. **Tie — not a differentiator.** |
| **Flyway** | Boot 4 **modularised this**: `flyway-core` alone no longer auto-runs migrations. You need `spring-boot-starter-flyway` **plus** `org.flywaydb:flyway-database-postgresql`. Runs on startup from `classpath:db/migration`, tracked in `flyway_schema_history`. Documented gotcha (silent no-op if you add only `flyway-core`). | `quarkus-flyway` + `flyway-database-postgresql`, `quarkus.flyway.migrate-at-start=true`. Comparable; arguably one less trap. |
| **Validation** | `spring-boot-starter-validation` → Hibernate Validator; `@Valid` on the request DTO; `MethodArgumentNotValidException` → 400 via `@RestControllerAdvice`. | `quarkus-hibernate-validator`; `@Valid` on the resource param; `ResteasyReactiveViolationException` → 400. Same Jakarta annotations. **Tie.** |
| **OpenAPI generation** | **springdoc-openapi 3.2.0** (not in the Boot BOM — pin it yourself). Boot 4 defaults to **Jackson 3** (`tools.jackson.*`, immutable `JsonMapper`), while swagger-core is still Jackson 2 based → the one genuine integration risk in this plan. Fallback in §4. | **`quarkus-smallrye-openapi` is built in**, no version juggling, `/q/openapi` + `/q/swagger-ui`. **Quarkus clearly wins this dimension.** |
| **Testing** | JUnit 5 + MockMvc/Mockito/AssertJ. Boot 4 also split the old catch-all `spring-boot-starter-test` into **per-technology test starters** (`spring-boot-starter-webmvc-test`, `-security-test`, `-data-jpa-test`, …) that `start.spring.io` now generates automatically. Ecosystem/examples are far larger, but most published tutorials still show Boot 3 layout. | `quarkus-junit5` + REST Assured + `@TestProfile`, **continuous testing** in dev mode, and **Dev Services** which auto-starts Postgres in Docker for dev/test with zero config. **Quarkus wins on day-to-day DX**; Spring wins on volume of answers. |
| **Learning curve (new to both)** | Large, but you are never the first person with a problem. Costs: `@EnableAutoConfiguration` "magic", and Spring Security's filter-chain DSL is fiddly. Boot 4 adds churn: renamed starters (`spring-boot-starter-web` → `spring-boot-starter-webmvc`), Jackson 3, split test starters. Most tutorials are Boot 3 and will look slightly wrong. | Cleaner, more modern docs; CDI/MicroProfile annotations feel standard. Costs: fewer tutorials for the exact error you hit, and build-time-vs-runtime behaviour differs from Spring intuition. |

### 3.1 Corrections to the earlier draft of this document

I re-verified every claim instead of carrying it forward. These were wrong or unverifiable:

| Earlier claim | What verification showed |
| --- | --- |
| "Spring Boot 4.1.x, e.g. 4.1.3" | **4.1.3 is `(SNAPSHOT)` only.** `start.spring.io` lists releases as **4.1.2** and **4.0.9**; 4.1.3/4.0.10 are snapshots and 4.2.0 is RC2. **Pin 4.1.2.** |
| "`spring-boot-starter-web`" | Renamed to **`spring-boot-starter-webmvc`** in Boot 4. Confirmed by the pom `start.spring.io` actually generates (§6). |
| "`spring-boot-starter-test` + `spring-security-test`" | Boot 4 replaced these with **per-technology test starters**. The generated pom has no `spring-boot-starter-test` at all. |
| "Quarkus has no canonical password hasher" | Wrong — `BcryptUtil` + `PasswordType.MCF` exist. Not a differentiator. |
| "Quarkus 3.31+" | 3.31 is old now. Current lines are **3.33 LTS** (3.33.4.2) and **3.40** (3.40.1.2). |
| "`./mvnw`" | Wrong for your shell. In PowerShell use **`.\mvnw.cmd`**. |
| "`<maven.compiler.release>25</maven.compiler.release>`" | The Boot parent uses the property **`<java.version>25</java.version>`**; that is what `start.spring.io` generates. |
| "OpenAPI risk: Jackson 3 vs swagger-core" | **Confirmed real** (Boot 4 = Jackson 3 / `tools.jackson.*`; swagger-core 2.2.x = Jackson 2) but **bounded**: springdoc **3.2.0** is explicitly built against Boot **4.1.2**. Keep the fallback, keep the week-1 gate. |

**Verification caveats worth knowing** (so you don't get misled while checking yourself):
- `docs.spring.io/spring-boot/4.1/...` currently serves a page whose banner says *"still in development… latest stable is 4.0.6"* and whose body says **4.1.0-RC1**. That page is stale relative to the artifacts. **Treat `start.spring.io` and your own `dependency:tree` as authoritative**, not that mirror.
- `search.maven.org`'s index is stale — it returned **0 results** for `spring-boot-starter-webmvc` and its newest `spring-boot-starter-web` is **3.5.3** (~mid-2025). Do not use it to confirm or deny Boot 4 artifacts.

---

## 4. Recommendation

**Spring Boot 4.1.2 on Temurin 25, built with the Maven wrapper.**

1. **Server-side session is native**, and it is what the rules ask for verbatim. FR-AUTH-02 ("reject the next request after logout/deactivation") is a one-line server-side invalidation instead of a cookie-expiry workaround. This is the reason.
2. **Spring Security 7.1 makes the authz matrix inspectable.** AT-02 ("API admin menolak request dari role User") and AT-04 (owner vs admin read, owner-only write) live in one `SecurityFilterChain` plus explicit Service-layer checks — you can point at both files in a code review. That directly serves the rule *"I must explain this code in review."*
3. **Lowest risk for someone new to both.** starter + wrapper + Maven is a well-trodden path; every error message already has an answer.
4. 4.1.x is the supported OSS line (4.0.x goes EOL 2026-12-31), so this is not a short-lived choice.

**Honest counterpoints (Quarkus would be the better pick if…):**
- It wins OpenAPI outright (zero-config `/q/openapi` + Swagger UI) — the one PRD requirement where Spring needs a third-party dependency and carries a version-matching risk.
- It wins Dev Services: Postgres is auto-provisioned for dev/test, no compose file, no Testcontainers wiring.
- It wins startup time/memory, and its docs are nicer.
- **If you tell me the session/cookie distinction does not matter to you, choose Quarkus instead.** That single requirement is the whole recommendation.

**Documented risk + fallback (keeps this plan decision-complete):**
- *Risk:* Boot 4's Jackson 3 vs springdoc 3.2.0's Jackson 2 could produce odd schema output or `NoSuchMethodError`s.
- *Week-1 gate (in P0):* load `/v3/api-docs` and `/swagger-ui/index.html` and confirm the contract renders. This must pass before P2 starts.
- *Fallback (no stack change):* hand-write `backend/src/main/resources/static/openapi.yaml` and point Swagger UI at it via `springdoc.swagger-ui.url`. PRD §5 only requires the contract be documented in OpenAPI; both routes satisfy it.

---

## 5. Build Order (mapped to FR IDs) — backend **and** frontend interleaved

One feature at a time, end to end: API + UI in the same phase, so each phase ends with something you can click. Test names carry PRD IDs (`AT03_rejects_zero_duration`).

| Phase | Backend | Frontend | FR / AT |
| --- | --- | --- | --- |
| **P0 — Skeleton & gates** | Generate the project from `start.spring.io` (Boot 4.1.2, Java 25, the dependency set in §6), keep `mvnw`/`mvnw.cmd`. `application.yml` reads everything from env vars; add `.env.example` with fake values. Prove `/actuator/health`. Backend on `:8080`. **Run the §4 OpenAPI gate now.** | Vite + React + TS (`strict: true`) in `frontend/`, `VITE_API_BASE_URL` in `.env.example`, one page that calls `/actuator/health` and shows the result — proves the two halves are wired. | AT-10 (part 1) |
| **P1 — Schema & seed** | Flyway `V1__init.sql`: `users`, `projects`, `timesheets` — unique email, unique project code, FKs, `CHECK (duration_minutes > 0)`. `V2__seed.sql`: fake admin + user + projects. `ddl-auto: validate` so Flyway stays the only schema authority. | Nothing feature-level; add the API client module (`src/api/client.ts`) that all later phases use, with `credentials: 'include'` so the session cookie flows. | PRD §4, AT-10 (part 2) |
| **P2 — Auth** | `UserEntity`/repo; `BCryptPasswordEncoder`; `POST /api/auth/login`, `POST /api/auth/logout` (204), `GET /api/me`; `HttpSession` + `SecurityFilterChain` (401 unauthenticated / 403 forbidden); reject inactive accounts; **identical failure message** for unknown email vs wrong password. | Login page, session-aware app shell, protected routes, logout button, "access denied" surface for 403. | FR-AUTH-01/02, AT-01 |
| **P3 — User management** | `GET /api/users`, `POST /api/users` (201), `PATCH /api/users/{id}` — name/role/status **only**, 409 on duplicate email; admin-only. Deactivation keeps timesheets linked. | Admin-only users screen: list, create with initial credentials, change role, deactivate. Hidden from role=User **and** blocked by the API. | FR-USER-01/02, AT-02 |
| **P4 — Projects** | `GET /api/projects` — active only, authenticated. | Project select used by the timesheet form. | PRD §4 |
| **P5 — Timesheet create & list** | `POST /api/timesheets` (201) — owner from session, never the body; `GET /api/timesheets` with pagination + date-range + project filters, scoped to the caller. Duration validated at DTO, service, **and** DB check. | New-entry form (date, project, activity, minutes, optional notes) with per-field validation errors; list with pagination and filters. | FR-TIME-01/02, AT-03 (create/read half) |
| **P6 — Timesheet detail, update, delete** | `GET /api/timesheets/{id}` (owner or admin read), `PUT` + `DELETE` (**owner only**, 403 otherwise, 204 on delete). Same duration rules on update. | Detail view, edit form, delete with confirmation. Admin sees records but no edit/delete controls — and the API refuses anyway. | FR-TIME-02/03/04, AT-03 (update/delete half), AT-04 |
| **P7 — Reports** | `GET /api/reports/timesheets`: `SUM(duration_minutes)` over rows matching filters **and** the caller's permissions; returns entry count, minutes, and hh:mm; inclusive `date_from`/`date_to`; reversed range → 400; empty → total 0 + empty list (not an error, not 404/503). Admin may add a user filter; a User cannot. | Report screen with date-range and project filters, totals in both minutes and hh:mm, and a user filter visible only to Admin. | FR-REPORT-01/02, AT-05 |
| **P8 — Contract, docs, acceptance run** | Confirm the OpenAPI contract; write [README.md](file:///c:/dev/timesheet/README.md) (dependency versions, setup, session mechanism, env vars, seed accounts, run + test commands); log the decision in [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md); fill [PROMPT_LOG.md](file:///c:/dev/timesheet/PROMPT_LOG.md). **Execute AT-01..AT-05 + AT-10 and paste real output.** | Update the README's frontend run instructions; verify the AT scenarios through the UI as well as via HTTP. | AT-10, PRD §7 |
| **P9 — CDC** | **Implemented** (2026-11-24, on request). `cdc/` is a Python worker (psycopg 3 + wal2json over logical-decoding SQL functions) that mirrors committed timesheets into MongoDB (`timesheet_projection`, `_id` = source id) with a `cdc_checkpoint` document; slot-before-snapshot and peek → apply → advance → checkpoint make a replay idempotent (FR-CDC-03). The report source is switched by `REPORT_SOURCE=postgres\|mongo` (`ReportSource` port, `@ConditionalOnProperty`), same response schema and access rules; with `mongo` it returns 503 when MongoDB is unreachable or the initial load has not finished. | — | FR-CDC-01..04, AT-06..09 |

---

## 6. Dependencies (each with a version and how you verify it)

### 6.1 Repository layout

```
timesheet/
├─ backend/     Spring Boot app (pom.xml, mvnw, mvnw.cmd, src/)
├─ frontend/    Vite + React + TS app
├─ docs/        PRD.md, decisions.md
├─ README.md, PROMPT_LOG.md
```

*(Assumption A2 — if you would rather have the Maven project at the repo root with `frontend/` beside it, say so; it changes paths, not the plan.)*

### 6.2 Backend — the authoritative dependency set

This list is **not** hand-assembled. I asked `start.spring.io` to generate the pom for Boot 4.1.2 / Java 25 / deps `web,security,validation,data-jpa,flyway,postgresql,actuator`, and this is what it returned (starter names, scopes and the fact that Boot 4 uses per-technology test starters are all evidence from that generated file):

| Artifact | Version | Why | How you verify |
| --- | --- | --- | --- |
| Temurin JDK | **25.0.5** | Your LTS; Boot 4.1 supports 17–26/27 | `java -version` — already run: `Temurin-25.0.5+8` |
| Maven | wrapper-managed (**3.10.1**; `wrapperVersion` 3.3.4, `distributionType=only-script`) | `mvn` is not on your PATH | `.\mvnw.cmd -v`; the pinned version is the `distributionUrl` in `backend/.mvn/wrapper/maven-wrapper.properties` |
| `spring-boot-starter-parent` | **4.1.2** | Current **release**; 4.1.3 is only a snapshot | `.\mvnw.cmd help:evaluate -Dexpression=project.parent.version -q -DforceStdout`, or look at the version list on `start.spring.io` (shows `4.1.2` and `4.0.9` as releases) |
| `spring-boot-starter-webmvc` | managed | Web layer. **Note the rename** from `-web` | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-webmvc` |
| `spring-boot-starter-security` | managed | Session + authz + `BCryptPasswordEncoder` | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.security` |
| `spring-boot-starter-validation` | managed | `@Valid` on request DTOs | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-validation` |
| `spring-boot-starter-data-jpa` | managed | Persistence layer | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-data-jpa` |
| `spring-boot-starter-flyway` | managed | **Required in Boot 4**; `flyway-core` alone silently stops migrating | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-flyway` |
| `org.flywaydb:flyway-database-postgresql` | managed (BOM) | Postgres dialect support for Flyway 11.x | `.\mvnw.cmd dependency:tree -Dincludes=org.flywaydb` and `.\mvnw.cmd help:evaluate -Dexpression=flyway.version -q -DforceStdout` |
| `org.postgresql:postgresql` | managed (BOM), scope `runtime` | JDBC driver | `.\mvnw.cmd dependency:tree -Dincludes=org.postgresql:postgresql` |
| `spring-boot-starter-actuator` | managed | `/actuator/health` for the P0 gate | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-actuator` |
| **test:** `spring-boot-starter-webmvc-test`, `-security-test`, `-data-jpa-test`, `-flyway-test`, `-validation-test`, `-actuator-test` | managed | Boot 4's **per-technology** test starters, replacing the old catch-all `spring-boot-starter-test` | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-` — you should see six `*-test` artifacts and **no** `spring-boot-starter-test` |
| `spring-boot-testcontainers` (test) | managed | Boot ↔ Testcontainers glue | `.\mvnw.cmd dependency:tree -Dincludes=org.springframework.boot:spring-boot-testcontainers` |
| **`org.testcontainers:testcontainers-postgresql`**, **`testcontainers-junit-jupiter`** (test) | managed (BOM) | Real Postgres for integration tests of Flyway + the report `SUM`. **Testcontainers 2.x renamed these** (`postgresql` → `testcontainers-postgresql`). **2.x is mandatory for you**: TC 1.x defaults to Docker API 1.32 and your Docker is **29.9.2**. | `.\mvnw.cmd dependency:tree -Dincludes=org.testcontainers`; `docker -v` |
| **`org.springdoc:springdoc-openapi-starter-webmvc-ui`** | **3.2.0** — **pin explicitly**, not in the BOM | OpenAPI + Swagger UI (built against Boot 4.1.2) | `.\mvnw.cmd dependency:tree -Dincludes=org.springdoc`; cross-check Maven Central / mvnrepository — 3.2.0 was published **2026-10-25** |
| Jackson | managed → **Jackson 3** (`tools.jackson.*`) | Boot 4 default; affects any hand-written JSON code and the springdoc risk | `.\mvnw.cmd dependency:tree -Dincludes=tools.jackson.core` |
| Compiler target | `<java.version>25</java.version>` | Boot-parent property (not `maven.compiler.release`) | Read `backend/pom.xml`; `.\mvnw.cmd compile` must print no "release version" warning |

**Rule of thumb:** pin the **BOM** (the parent), not individual libraries. Only springdoc needs an explicit `<version>`. Prefer `.\mvnw.cmd dependency:tree` over any website — the tree is ground truth for *your* build. If you want to know what's outdated later: `.\mvnw.cmd versions:display-dependency-updates`.

### 6.3 Frontend — versions verified against the live npm registry

| Package | Version | How you verify |
| --- | --- | --- |
| Node | 26.13.0 | `node -v` (already run) |
| npm | 11.20.0 | `npm -v` (already run) |
| `vite` | 8.3.8 | `npm view vite version` (already run) |
| `react` / `react-dom` | 19.3.1 | `npm view react version` (already run) |
| `typescript` | 7.0.2 | `npm view typescript version` (already run). Note this is the **native TS 7** compiler line — if `@typescript-eslint` or your editor lags, pinning TS 6.x is a legitimate, low-cost fallback. |
| `@vitejs/plugin-react` | 6.3.0 | `npm view @vitejs/plugin-react version` (already run) |
| `vitest` | 5.1.1 | `npm view vitest version` (already run). **Status at P0 (2026-11-23): not installed, deliberately.** Neither the P0 row (§5) nor P1 requires a frontend test runner, and the PRD's tests (AT-01..AT-05, AT-10) are API/end-to-end. Install it in the phase that adds the first frontend test, re-running `npm view vitest version` then — TS 7.0.2 compatibility is unverified until it actually runs. |

Re-check at scaffold time with `npm view <pkg> version`; pin exact versions in `package.json` (no `^`) so the README's version table stays true.

### 6.4 Not chosen (for the record)

Quarkus would pin `quarkus.platform.version` and verify with `.\mvnw.cmd dependency:tree -Dincludes=io.quarkus`; extensions: `quarkus-rest`, `quarkus-hibernate-orm`, `quarkus-hibernate-validator`, `quarkus-flyway`, `quarkus-jdbc-postgresql`, `quarkus-smallrye-openapi`, `quarkus-security-jpa`, `quarkus-elytron-security-common`, `quarkus-junit5`, `rest-assured` (+ `quarkus-undertow` if you insist on a real `HttpSession`). Current lines: 3.33 LTS / 3.40.

---

## 7. Package Layout (api / service / persistence)

```
backend/src/main/java/com/example/timesheet/
├─ TimesheetApplication.java
├─ api/                      # Presentation — DTO mapping, input validation, HTTP status. NO business logic, NO repository calls.
│  ├─ controller/            AuthController, UserController, ProjectController,
│  │                         TimesheetController, ReportController
│  ├─ dto/
│  │  ├─ request/            LoginRequest, UserCreateRequest, UserPatchRequest,
│  │  │                      TimesheetRequest, TimesheetQuery, ReportQuery
│  │  └─ response/           MeResponse, UserResponse, ProjectResponse,
│  │                         TimesheetResponse, ReportResponse, PageResponse
│  └─ error/                 GlobalExceptionHandler (@RestControllerAdvice),
│                            ApiErrorResponse → 400/401/403/404/409/503
├─ service/                  # Logic — business rules, permission checks, @Transactional.
│  ├─ AuthService            login/logout, identical failure message, inactive rejection
│  ├─ UserService            create/patch, 409 duplicate email, role/status rules
│  ├─ ProjectService         active projects only
│  ├─ TimesheetService       owner-from-session, duration rules, filters, pagination
│  ├─ ReportService          SUM + hh:mm, inclusive range, empty = 0 + []
│  └─ CurrentUserProvider    the only place the session principal is read; returns user id
├─ persistence/              # Persistence — entities + repositories ONLY.
│  ├─ entity/                UserEntity, ProjectEntity, TimesheetEntity
│  └─ repository/            UserRepository, ProjectRepository, TimesheetRepository
│                            (+ report SUM projection)
└─ config/                   SecurityConfig (filter chain, 401/403), SessionConfig,
                             PasswordEncoderConfig

backend/src/main/resources/
├─ application.yml           everything from env vars; ddl-auto: validate
└─ db/migration/             V1__init.sql, V2__seed.sql

backend/src/test/java/com/example/timesheet/
├─ .../AT01AuthTest.java     AT02UserAdminTest.java   AT03TimesheetDurationTest.java
├─ .../AT04AuthorizationTest.java  AT05ReportTest.java
└─ support/                  Testcontainers Postgres base class

frontend/
├─ src/
│  ├─ main.tsx, App.tsx, router.tsx
│  ├─ api/                   client.ts (fetch + credentials:'include', error → 400/401/403/404/409), types.ts
│  ├─ features/auth/         LoginPage, useSession, RequireAuth, RequireRole
│  ├─ features/users/        UserListPage, UserFormDialog
│  ├─ features/timesheets/   TimesheetListPage, TimesheetForm, TimesheetDetailPage
│  ├─ features/reports/      ReportPage, ReportFilters
│  └─ components/            AppShell, layout, form field primitives
└─ .env.example              VITE_API_BASE_URL=http://localhost:8080
```

**How this satisfies the rules:** controllers talk only to services; DTOs — never entities — cross the API boundary; `password_hash` never leaves `service/`; every operation re-checks authorization in the service even though the route is already secured; a User can never reach another user's row via list, detail, or a report user-filter.

---

## 8. Assumptions & Decisions

| # | Decision | Status |
| --- | --- | --- |
| A1 | Backend framework = **Spring Boot 4.1.2** on Temurin 25, Maven wrapper | decided here → to be recorded in [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md) |
| A2 | Repo layout = `backend/` + `frontend/` siblings | assumed; say the word if you prefer root-level Maven |
| A3 | Base package `com.example.timesheet`, groupId `com.example` | **your choice** |
| A4 | Session store = in-memory `HttpSession` (single lab instance); JDBC/Redis only if clustering ever appears | assumed; documented in README per the rules |
| A5 | OpenAPI = springdoc **3.2.0** primary, static `openapi.yaml` fallback behind a P0 gate | decided |
| A6 | Tests hit a **real Postgres via Testcontainers 2.x**, not H2 | decided — H2 would not exercise the Flyway migrations or the `CHECK` constraint that AT-03 depends on |
| A7 | Build order is **interleaved per feature** (API + UI together) | **your choice** |
| A8 | CDC (§8) stays out of scope until you ask | per the rules |
| A9 | Delivery = this document + the P0..P8 plan; **no code until you approve** | per your instruction |

**Open questions the PRD leaves silent** — the rules say don't guess, ask. Both were raised and are now **decided** (recorded in [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md)):

- (a) **403 vs 404** when a non-owner requests another user's timesheet by id → **404 when the row is not visible to the caller, 403 when it is visible but the operation is not allowed for their role** (so a User gets 404 for another user's row, an Admin gets 200 on read but 403 on write). Decided 2026-11-24; applied in P6.
- (b) Status for a login attempt by an inactive account → **401 with the same generic message** as an unknown email or a wrong password, so it is indistinguishable from a bad password. Decided 2026-11-23; applied in P2.

---

## 9. Verification (end-to-end)

1. `java -version` and `.\mvnw.cmd -v` both show **25** → A1/A3.
2. `.\mvnw.cmd help:evaluate -Dexpression=project.parent.version -q -DforceStdout` → **4.1.2**.
3. `.\mvnw.cmd dependency:tree` → six `spring-boot-starter-*-test` artifacts (`actuator`, `data-jpa`, `flyway`, `security`, `validation`, `webmvc`); `spring-boot-starter-webmvc` present; `flyway-database-postgresql` present; Jackson resolved under `tools.jackson.*`; Testcontainers under `testcontainers-*`.
   **Corrected at P0 (verified, 2026-11-23):** `spring-boot-starter-test` *does* appear in the tree. `spring-boot-starter-actuator-test` pulls it in transitively, together with `spring-boot-starter-micrometer-metrics-test`; the other five `*-test` starters pull only their own narrower artifacts. The pom is unmodified `start.spring.io` output — only this expectation was wrong, so "no `spring-boot-starter-test`" must not be used as a pass/fail criterion.
4. `.\mvnw.cmd spring-boot:run` → `/actuator/health` is `UP`, then open `/v3/api-docs` and `/swagger-ui/index.html` → **the §4 OpenAPI gate**. If this fails, switch to the static-`openapi.yaml` fallback before writing P2 code.
5. `.\mvnw.cmd test` → green, and test classes are named `AT01…AT05` (rules: tests named after PRD IDs).
6. `npm run dev` in `frontend/` → the app loads and reports a healthy backend.
7. Run **AT-01..AT-05 + AT-10** by hand per PRD §6 and record step / expected / actual / Pass-Fail (AT-10 starts from a clean checkout: migrations, seed, app, tests).
8. `npm view <pkg> version` for each frontend pin, re-confirmed at scaffold time.

---

## 10. Proposed Changes on Approval

You asked for no code, so execution is limited to recording the decision and prepping the skeleton — nothing else:

| File | Change |
| --- | --- |
| [docs/decisions.md](file:///c:/dev/timesheet/docs/decisions.md) | Add the dated decision: **Spring Boot 4.1.2 / Temurin 25 / Maven wrapper**; reason (server-side session + FR-AUTH-02); alternatives considered (Quarkus 3.33 LTS, Spring Boot 4.0.x); the springdoc/Jackson-3 fallback; the two silent PRD points from §8. |
| [README.md](file:///c:/dev/timesheet/README.md) | Add the version table from §6 and the run/test commands, ready to fill in as P0 lands. |
| This document | Already updated — kept as the single plan of record. |

**P0 scaffolding is a separate go-ahead.** Say "start P0" and I will generate the backend project, the wrapper, `.env.example`, and the Vite app — and stop there for review.

---

### Sources

- [System Requirements :: Spring Boot](https://docs.spring.io/spring-boot/4.1/system-requirements.html) *(stale mirror — see §3.1 caveat)*
- [start.spring.io](https://start.spring.io/) — authoritative release list (4.1.2, 4.0.9) and Java 25 option
- [Spring Boot 4.1: Release History & Support Lifecycle](https://versionlog.com/spring-boot/4.1/) — 4.1.0 GA 2026-06-10
- [Spring Boot Versions, EOL Dates, and Latest Releases](https://www.herodevs.com/blog-posts/spring-boot-versions-eol-dates-and-latest-releases-april-2026) — 4.0.x EOL 2026-12-31
- [Modular auto-configuration in Spring Boot 4](https://www.logicbig.com/tutorials/spring-framework/spring-boot/modular-auto-configuration-boot-4.html) — `spring-boot-starter-web` → `spring-boot-starter-webmvc`
- [Why Spring Boot Isn't Running Flyway Migrations on Startup](https://www.javathinking.com/blog/spring-boot-application-is-not-running-flyway-migrations-on-startup/) — `spring-boot-starter-flyway` is now required
- [Introducing Jackson 3 support in Spring](https://spring.io/blog/2025/10/07/introducing-jackson-3-support-in-spring/) — `tools.jackson`, immutable `JsonMapper`
- [springdoc-openapi](https://springdoc.org/index.html) — 3.2.0 · [v3.2.0 release](https://newreleases.io/project/github/springdoc/springdoc-openapi/release/v3.2.0) — built on Boot 4.1.2
- [Spring Security 7: What's New](https://howtodoinjava.com/spring-security/spring-security-7/) — Spring Security 7.1 with Boot 4.1
- [Authentication mechanisms in Quarkus](https://quarkus.io/guides/security-authentication-mechanisms) — no clustered HTTP sessions; encrypted cookie
- [BcryptUtil (Quarkus Elytron Security)](https://javadoc.io/doc/io.quarkus/quarkus-elytron-security-common/3.18.0/io/quarkus/elytron/security/common/BcryptUtil.html) · [PasswordType.MCF](https://javadoc.io/static/io.quarkus/quarkus-security-jpa/1.11.0.Final/io/quarkus/security/jpa/PasswordType.html)
- [SmallRye OpenAPI | Quarkus Extensions](https://quarkus.io/extensions/io.quarkus/quarkus-smallrye-openapi/) — last released 2026-11-11
- [Quarkus 3.31 - Full Java 25 support](https://cn.quarkus.io/blog/quarkus-3-31-released/) · [Quarkus 3.33.4.2 LTS](https://pt.quarkus.io/blog/quarkus-3-33-4-2-released/) — 2026-11-09
- [Migrating to Testcontainers 2.0: Artifact Renames](https://ankurm.com/migrating-to-testcontainers-2-0-artifact-renames-package-moves-junit-6/) — `postgresql` → `testcontainers-postgresql`; Docker API 1.44 for Engine 29
