# Timesheet App

Mini project: Timesheet application (see [docs/PRD.md](docs/PRD.md)).

Technical decisions live in [docs/decisions.md](docs/decisions.md).

> **Status:** scaffolding not yet created. Rows marked *(pending)* are confirmed at Phase P0/P1 as the code lands. Nothing below is claimed to run until it does.

## Stack

| Component | Version | How to verify |
| --- | --- | --- |
| Backend framework | Spring Boot **4.1.2** | `cd backend` → `.\mvnw.cmd help:evaluate -Dexpression=project.parent.version -q -DforceStdout` |
| JDK | Temurin **25** (LTS) — local install is 25.0.5 | `java -version` |
| Build tool | Maven via **wrapper** (`mvnw.cmd`); `mvn` is not on PATH | `cd backend` → `.\mvnw.cmd -v` |
| Database | PostgreSQL | *(pending — Phase P1)* |
| Persistence / migrations | Spring Data JPA + Flyway `spring-boot-starter-flyway` (`ddl-auto: validate`) | `cd backend` → `.\mvnw.cmd dependency:tree -Dincludes=org.flywaydb` |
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

*(pending — the exact variable names are defined in Phase P1 once the datasource is wired.)*

## Setup

*(pending — Phase P0/P1. Will cover: starting PostgreSQL, running Flyway migrations, loading seed data.)*

## Session mechanism

Authentication uses a **server-side session** (`HttpSession`), so logging out or deactivating an account takes effect on the account's very next request (FR-AUTH-02). *(pending — the concrete cookie name, timeout, and session-fixation handling are documented here in Phase P2.)*

## Seed accounts

*(pending — Phase P1. Fictional accounts only. Credentials will be listed here for local use.)*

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
npm test
```

Test names carry PRD IDs, e.g. `AT03_rejects_zero_duration`.

## Acceptance test results

*(pending — AT-01..AT-05 and AT-10 per PRD §6, with step / expected / actual / Pass-Fail recorded in Phase P8.)*
