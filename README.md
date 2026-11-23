# Timesheet App

Mini project: Timesheet application (see [docs/PRD.md](docs/PRD.md)).

Technical decisions live in [docs/decisions.md](docs/decisions.md).

> **Status:** Phases **P0** (skeleton & gates) and **P1** (schema & seed) are in place and verified. P0: backend and frontend scaffolded, `/actuator/health` is `UP`, the OpenAPI endpoints render, CORS is configured. P1: Flyway `V1` (schema) + `V2` (seed) apply cleanly to an **empty** PostgreSQL 17 database, the app starts with `ddl-auto: validate`, and the frontend has the single API client (`frontend/src/api/client.ts`) that later phases build on. Everything from P2 onward is still to come. Rows marked *(pending)* are confirmed as the code lands in later phases. Nothing below is claimed to run until it does.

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
├─ docs/        PRD.md, decisions.md
├─ README.md
└─ PROMPT_LOG.md
```

Backend package structure: `com.example.timesheet.api` (presentation) / `.service` (logic, permissions, transactions) / `.persistence` (entities, repositories).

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
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed to call the API with credentials (default `http://localhost:5173`) |

The frontend reads `VITE_API_BASE_URL` from `frontend/.env` (see `frontend/.env.example`).
Browser calls are cross-origin in development, so the backend has to allow the Vite
origin via `APP_CORS_ALLOWED_ORIGINS`; without it the page reports the missing config
rather than calling the API.

Every call to the backend goes through `frontend/src/api/client.ts`. It is the single
place that reads the base URL and that always sends `credentials: 'include'`, so the
session cookie travels with the request; a failed response is turned into an `ApiError`
carrying its HTTP status for the caller to branch on.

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

## Session mechanism

Authentication uses a **server-side session** (`HttpSession`), so logging out or deactivating an account takes effect on the account's very next request (FR-AUTH-02). *(pending — the concrete cookie name, timeout, and session-fixation handling are documented here in Phase P2.)*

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
runner yet: the plan pins `vitest` for the first frontend test, and nothing in P0 or P1
needs one.

Integration tests need Docker running. In a restricted sandbox, Testcontainers' write of
`~/.testcontainers.properties` can make the command exit non-zero even though all tests
passed; running the same command in your own terminal is unaffected.

## Acceptance test results

*(pending — AT-01..AT-05 and AT-10 per PRD §6, with step / expected / actual / Pass-Fail recorded in Phase P8.)*
