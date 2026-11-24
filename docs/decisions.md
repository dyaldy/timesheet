# Technical Decisions and Known Limitations

## Decisions

(date, decision, reason, alternatives considered)

### 2026-11-23 — Backend framework: Spring Boot 4.1.2 on Temurin 25, Maven wrapper

**Decision.** Build the backend with **Spring Boot 4.1.2**, targeting **Temurin JDK 25 (LTS)**, built with the **Maven wrapper** (`mvnw.cmd`). Backend lives in `backend/`, frontend in `frontend/`.

**Reason.** The deciding requirement is the one the project rules state verbatim: *"Auth uses a server-side session."* Combined with FR-AUTH-02 and the rule that a deactivated user loses access on their next request, the backend must be able to **invalidate a session server-side**. Spring Security 7.1 + the servlet `HttpSession` provides exactly that. Secondary reasons:

1. The authorization matrix (owner vs admin read, owner-only write, admin-only user management) lives in one `SecurityFilterChain` plus explicit Service-layer checks, so it is inspectable in a code review — this matters for AT-02 and AT-04.
2. Lowest risk for a developer new to both frameworks: the largest body of examples and error explanations.
3. The 4.1.x line is the current OSS-supported line (Boot 4.0.x reaches end of support 2026-12-31).

**Note on reasoning we rejected.** Password hashing is **not** a reason to prefer Spring. Quarkus also ships framework-provided bcrypt (`io.quarkus.elytron.security.common.BcryptUtil.bcryptHash`, and `@Password(PasswordType.MCF)` via `quarkus-security-jpa`). Both satisfy PRD §4 ("use the framework's authentication library for password hashing").

**Alternatives considered.**
- **Quarkus (3.33 LTS / 3.40).** Rejected on the session requirement only. Quarkus documents that it *"does not support clustered HTTP sessions"*; form auth stores identity in an **encrypted cookie**, which cannot be revoked before it expires (only by rotating the encryption key), so FR-AUTH-02 would need an extra per-request database check. A genuine `HttpSession` is available only by adding `quarkus-undertow`, which negates Quarkus's startup/memory advantage. Quarkus is otherwise **stronger** on two of the compared dimensions: OpenAPI (`quarkus-smallrye-openapi` works with zero configuration) and testing DX (Dev Services auto-starts PostgreSQL; continuous testing in dev mode).
- **Spring Boot 4.0.x.** Rejected: end of OSS support 2026-12-31, and 4.1.x costs nothing extra to adopt now.
- **Spring Boot 3.5.x.** Rejected: out of date relative to the 4.x line, and 4.1.x is the supported line today.

**Known friction accepted with this choice (Boot 4 specifics).**
- Starters were renamed: `spring-boot-starter-web` → `spring-boot-starter-webmvc`.
- Test support was split into per-technology starters (`spring-boot-starter-webmvc-test`, `-security-test`, `-data-jpa-test`, …). The catch-all `spring-boot-starter-test` is no longer generated.
- Flyway auto-configuration now requires `spring-boot-starter-flyway`; adding only `flyway-core` silently stops migrations from running.
- Boot 4 defaults to **Jackson 3** (`tools.jackson.*`, immutable `JsonMapper`), while swagger-core is still Jackson 2 based. Most published tutorials still describe Boot 3 layout.

**OpenAPI approach and fallback.** Primary: `org.springdoc:springdoc-openapi-starter-webmvc-ui` **3.2.0** (pinned explicitly — it is not in the Boot BOM; 3.2.0 is built against Boot 4.1.2). Because of the Jackson 3 / swagger-core Jackson 2 mismatch, Phase P0 includes a gate: confirm `/v3/api-docs` and `/swagger-ui/index.html` render the contract before any authentication code is written. If the gate fails, the fallback is a hand-written `backend/src/main/resources/static/openapi.yaml` referenced via `springdoc.swagger-ui.url`. PRD §5 only requires the contract be documented in OpenAPI, so both routes satisfy it. The stack does not change either way.

**Versions and how each was verified.** Recorded in README.md, with a verification command per version.

### 2026-11-23 — Other decisions taken with the above

| Decision | Choice | Reason |
| --- | --- | --- |
| Session store | In-memory `HttpSession` | Single lab instance. JDBC/Redis session stores only if the app is ever clustered. Mechanism to be documented in README per the rules. |
| Schema authority | Flyway only; JPA `ddl-auto: validate` | Rule: "Schema changes only through Flyway migrations." |
| Integration tests | Real PostgreSQL via **Testcontainers 2.x** (`testcontainers-postgresql`) | H2 would not exercise the Flyway migrations or the `duration_minutes > 0` CHECK constraint that AT-03 depends on. Testcontainers **2.x** is also mandatory here: 1.x defaults to Docker API 1.32 and this machine runs Docker 29.9.2. |
| Repository layout | `backend/` and `frontend/` at the repo root | Keeps the two build systems from sharing a root. |
| Base package / groupId | `com.example.timesheet` / `com.example` | Neutral placeholder; no domain collision. |
| Build order | Interleaved per feature (API + UI in the same phase) | Each phase ends in something demonstrable. |
| CDC (PRD §8) | Implemented in P9 (2026-11-24), when asked | Optional in the PRD; the rules say do not start it until asked, so it waited for "start p9". See the P9 entry below. |

### 2026-11-23 — PRD §4 vs §5: `active` in the schema, `status` in the API

**Conflict.** PRD §4 lists the `users` and `projects` column as **`active`** (boolean). PRD §5 and FR-USER-02 describe `PATCH /api/users/{id}` as changing **"status"**, and §5's payload examples name the values `ACTIVE` / `INACTIVE`.

**Decision (user, 2026-11-23).** Keep the schema exactly as PRD §4 specifies: `active BOOLEAN NOT NULL DEFAULT true` on `users` and `projects`. Expose it in the API as `status` = `ACTIVE` / `INACTIVE`. The boolean ↔ string mapping lives in the **DTO layer**, not in the database.

**Reason.** §4 is the data-model section and is the narrower, more explicit statement about column names; §5 describes the HTTP surface, where `status` reads better and matches the documented enum values. Putting the mapping in the DTO keeps the schema matching the PRD table verbatim and keeps the wire format matching §5 verbatim. Consequence: no `CHECK (status IN (...))` constraint exists — the column is a boolean, so the value space is enforced by the type.

### 2026-11-23 — P0 corrections to the build plan and README

Four claims in `.trae/documents/backend-framework-decision-and-build-plan.md` and `README.md` were factually wrong when checked during P0. All four were corrected in place; the plan is still the plan of record.

| Item | Was | Now | Evidence |
| --- | --- | --- | --- |
| Maven version | "wrapper-managed 3.9.x" | **3.10.1** (`wrapperVersion` 3.3.4, `distributionType=only-script`) | `backend/.mvn/wrapper/maven-wrapper.properties` |
| `spring-boot-starter-test` | §9 item 3 asserted it is absent and implied using that as a pass/fail criterion | It **is** in the tree: `spring-boot-starter-actuator-test` pulls it in transitively, plus `spring-boot-starter-micrometer-metrics-test`; the other five `*-test` starters do not. The pom is unmodified `start.spring.io` output — only the expectation was wrong. | `mvn dependency:tree` → `target/dependency-tree.txt` |
| `vitest` | Listed as if P0/P1 required it | **Not installed, deliberately.** No P0 or P1 task needs a frontend test runner; the PRD's tests (AT-01..AT-05, AT-10) are API/end-to-end. Install it in the phase that adds the first frontend test, re-checking TS compatibility then. | `backend`/`frontend` package manifests |
| Testcontainers DB image | `postgres:latest` | **Pinned to `postgres:17`**, matching the local dev database. `latest` currently resolves to PostgreSQL 19, which Flyway has not been verified against. | `TestcontainersConfiguration.java`; tests ran on 17.12 |
| `docker-compose.yml` Postgres image | `postgres:18.7-alpine`, with the data volume at `/var/lib/postgresql` | **`postgres:17`**, volume at `/var/lib/postgresql/data` | PRD §4 names only "PostgreSQL", no version. 17 is the only major actually verified here: the tests pin it, `V1`/`V2` applied cleanly on it, and the running `timesheet-postgres` container is 17 mounting `/var/lib/postgresql/data`. 18.7 was the outlier — never run against Flyway — so aligning the compose file to 17 keeps one tested version rather than introducing a second, unverified one. |

### 2026-11-23 — Login by an inactive account → 401, same generic message

**Decision (user, 2026-11-23).** A login attempt by an **inactive** account returns **401** with **the same message** as an unknown email or a wrong password (`"Invalid email or password"`). All three cases are indistinguishable in the response.

**Why it was raised.** PRD §4/§5 fix the message for *unknown email* and *wrong password* (FR-AUTH-01) but say nothing about an account that exists and is disabled. The rules say to ask rather than guess, so it was asked; this records the answer.

**Reason.** Extending the identical-message rule to inactive accounts keeps the login endpoint from disclosing which accounts exist and which are disabled. FR-AUTH-01 already requires the caller not be told which of email/password was wrong; a distinct status for "inactive" would leak an account's existence and state.

**Evidence.** `AT01AuthTest` asserts the three failure bodies are byte-identical, and separately that a deactivated user loses access on the very next request (FR-AUTH-02) — see README, "Acceptance test results".

### 2026-11-23 — P3 user management: email normalization and admin safety guards

Two points the PRD leaves open for `POST`/`PATCH /api/users`. Both were asked before coding; these record the answers.

**1. Email is normalized (trim + lowercase) on write, and login normalizes the same way.**
PRD §4 fixes `email` as `UNIQUE` but does not say whether uniqueness is case-sensitive. `UserService.create` stores `email.trim().toLowerCase(Locale.ROOT)`, and `AuthService.authenticate` normalizes the submitted email before `findByEmail`, so an account created as `Admin@Example.com` signs in as `admin@example.com`. **Reason:** prevents one person holding two accounts that differ only in letter case, and keeps a single canonical form for the `UNIQUE` index. `Locale.ROOT` avoids the Turkish-İ locale trap. **Evidence:** `AT02UserAdminTest` asserts a created account is stored lower-cased and that a duplicate differing only in case returns 409.

**2. Deactivating your own account is blocked (403), and so is removing the last active admin (403).**
`PATCH /api/users/{id}` refuses to set `status = INACTIVE` when the caller is that same account, and refuses any change (demote-to-USER or deactivate) that would leave **zero** active admins. Both are `403` with distinct messages (`You cannot deactivate your own account`, `The system must keep at least one active admin`). **Reason:** without the first, an admin locks themselves out mid-session; without the second, demoting/deactivating the only remaining admin leaves the system with no one able to manage users, and users are deactivated rather than deleted (FR-AUTH-02) so there is no recovery path. The PRD is silent on both, so they were raised rather than guessed. **Evidence:** `AT02UserAdminTest` (`self-deactivate → 403`, `last-admin demote → 403`).

### 2026-11-24 — Another user's timesheet by id: 404 when it is not visible, 403 when it is

**Decision (the assistant was asked to settle this, 2026-11-24).** For `GET`, `PUT` and `DELETE /api/timesheets/{id}` the status follows **whether the row is visible to the caller**, not which permission is missing:

| Caller | `GET` own | `GET` another user's | `PUT`/`DELETE` own | `PUT`/`DELETE` another user's | unknown id |
| --- | --- | --- | --- | --- | --- |
| **User** | 200 | **404** | 200 / 204 | **404** | 404 |
| **Admin** | 200 | 200 | 200 / 204 | **403** | 404 |

(200 = `GET` and a successful `PUT`; 204 = a successful `DELETE`.)

**Reason.** The rule behind the whole table is one sentence: **404 when the row is not visible to the caller, 403 when it is visible but the operation is not allowed for their role.**

- A **User** may never reach another user's data "through the list, the detail endpoint, or a user filter on the report" (PRD §2, project rules). From a User's point of view someone else's row does not exist anywhere, so the detail endpoint must not become the one place that reveals it. Answering **404** rather than **403** stops a User from probing ids to learn which timesheets exist and how many there are — a 403 would confirm the row is real.
- An **Admin** *can* read every row (PRD §2: "Baca timesheet milik user lain | Ya"), so a row's existence is not a secret from an Admin. An Admin `PUT`/`DELETE` on someone else's entry is therefore a plain authorization failure — the row is visible but admins may not edit it (PRD §2: "Ubah atau hapus timesheet milik user lain | Tidak") — which is exactly what **403** means.

**Alternatives considered.**
- **403 everywhere for a non-owner.** Rejected: it makes the endpoint an existence oracle for a User, contradicting the "never access another user's data" rule the PRD states three times.
- **404 for the Admin write as well.** Rejected: an Admin can already read the row, so 404 would be false information, and it would hide the genuine "admin may not edit others' entries" rule.
- **404 everywhere for a non-owner, including non-ADMIN writes by role.** Rejected for the same reason as the previous option, and because it erases the distinction between "you cannot see this" and "you can see it but may not change it".

**Consequences for P6.** `TimesheetService` resolves the row, then picks the status from `(rowVisibleToCaller, operationAllowed)`: one `requireModifiable` helper returns the entry when the caller owns it, 403 when the caller is an Admin and the row is someone else's, and 404 otherwise (`isVisibleTo`). The frontend adds no case of its own — the detail response carries an `editable` flag so the UI hides the edit/delete controls, while a 404 still renders "not found" and a 403 renders "not allowed".

**Evidence.** `com.example.timesheet.AT04AuthorizationTest` (5 tests) walks the whole table over the real filter chain: a User reads their own entry (200, `editable=true`); a User is refused another user's entry as 404 on `GET`, `PUT` **and** `DELETE`; an Admin reads another user's entry (200, `editable=false`) but gets 403 with `TimesheetService.MODIFY_MESSAGE` on `PUT`/`DELETE`; an unknown id is 404 for both roles; and the detail API needs a session (401). `.\mvnw.cmd test` → `Tests run: 51, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` — see README, "Acceptance test results".

### 2026-11-24 — Report endpoint: no 503 path; the code is reserved for the CDC phase

**Decision (user, 2026-11-24).** `GET /api/reports/timesheets` has **no 503 response** in this phase. 503 is **not** returned by the report endpoint today; the status stays reserved for the optional CDC data source (PRD §8), which is deferred and not started until asked. The report reads PostgreSQL directly through `TimesheetRepository.summarize` and aggregates with `SUM(duration_minutes)` per request.

**Why it was raised.** PRD §5 maps **503** to *"report data source unavailable or not ready"*. PRD §8/§9 describe a CDC→MongoDB feed as **optional**, and the rules say not to start CDC until asked. Until that feed exists there is nothing that can be "unavailable or not ready", so a 503 handler would be unreachable code — which the rules forbid ("don't add error handling for scenarios that can't happen") and which a reviewer could not exercise.

**Options.** (a) Skip 503 and document it (chosen); (b) emit 503 whenever the report has no rows. Option (b) was rejected because "no entries match the filters" is defined by the rules as **total 0 and an empty list, not an error**, and 503 would also mislabel a genuinely empty result as a failure. (The reversed-range case stays 400, and the empty case stays 200.)

**Consequences.** `ReportService.summarize` returns `ReportResponse` for every valid request; there is no readiness check and no `503` branch in `GlobalExceptionHandler` (its javadoc now says the status is reserved for the CDC phase). If CDC is later started, the 503 path is added in that phase together with the readiness probe that can actually produce it.

**Superseded (2026-11-24, P9).** CDC was started ("start p9"), so the reserved status now has a source that can produce it: with `REPORT_SOURCE=mongo`, the report returns 503 when MongoDB cannot be read or when the CDC initial load has not finished. The PostgreSQL source still never returns 503 and its empty result is still a 200 with totals of 0. See "P9 (CDC)" below.

**Evidence.** `com.example.timesheet.AT05ReportTest` (8 tests) covers the endpoint over the real filter chain — PRD walkthrough totals, inclusive bounds, reversed range → 400, empty → `total 0` + `[]` (200, not 404/503), a User sees only their own rows, a User filtering by another user → 403, an Admin may filter by user, and no session → 401.

### 2026-11-24 — P8 acceptance run: how AT-10 was executed

**Decision.** AT-10 ("start from a fresh setup and follow the README to run the
migration, seed, app and test") was executed against a **scratch database** created
empty inside the same PostgreSQL 17 container (`timesheet_p8`). The development
database `timesheet` was left untouched and the scratch database was dropped
afterwards.

**Why it was raised.** The README's own command is `docker compose up -d`, which
starts the development database. A literally "fresh" run would need
`docker compose down -v`, but that destroys the development data volume as a side
effect of a documentation check. An empty database in the same instance reproduces
exactly what AT-10 has to observe — Flyway applying `V1` then `V2` to
`<< Empty Schema >>` — without a destructive step, and it is the same method P1 used
to verify the migrations.

**Alternatives considered.** (a) Scratch database (chosen); (b) `docker compose down -v`
then `up -d` — rejected for destroying dev data; (c) rely on the integration tests,
which already start a throwaway Testcontainers database — rejected because AT-10 is
about following the README, not about the test harness.

**Evidence.** Flyway on the empty database: `Current version of schema "public":
<< Empty Schema >>` → `Migrating ... "1 - init"` → `"2 - seed"` →
`Successfully applied 2 migrations ... now at version v2`; the app then started with
`ddl-auto: validate` and no validation error; the seed held 3 users / 3 projects /
0 timesheets; the full suite was `Tests run: 59, Failures: 0, Errors: 0, Skipped: 0`,
`BUILD SUCCESS`. The step / expected / actual table is in the README, "AT-10 — fresh
setup walkthrough", and the same scenarios were also walked over HTTP (401 → 403 →
login 200 → report totals → logout 204 → 401). The OpenAPI contract at `/v3/api-docs`
lists all nine paths of PRD §5, the report endpoint included.

### 2026-11-24 — P9 (CDC): how the optional phase was built

**Decision (user, 2026-11-24, on "start p9").** PRD §8 was implemented, using: an
**env-var switch** for the report source; **wal2json** as the logical-decoding output
plugin; **psycopg 3** as the PostgreSQL driver; and **scripted runs with recorded output**
as the acceptance evidence.

**The report source is a property, not a code fork.** `ReportSource` is a port with two
implementations — `PostgresReportSource` (default) and `MongoReportSource` — chosen by
`app.report.source` (`REPORT_SOURCE=postgres|mongo`) through `@ConditionalOnProperty`.
`ReportService`, the DTOs and the access rules are untouched by the switch: the scope
(`scopedUserId`) is still decided in the service layer and merely handed to the source,
so a User sees only their own rows and still gets 403 for a foreign `userId`
(FR-REPORT-02) whichever store answers. Reason: PRD §9 asks for the source to be
switchable, and keeping the permission decision out of the source means there is only one
place to review it.

**The 503 readiness probe reads the worker's own progress.** With `REPORT_SOURCE=mongo`,
`GET /api/reports/timesheets` returns 503 when (a) MongoDB cannot be read, or (b) the
`cdc_checkpoint` document's `snapshot_done` is absent or false — the initial load has not
finished, so the mirror is incomplete and its totals would be too low. The flag already
exists for FR-CDC-04, so no new readiness signal was added. An empty mirror *after* a
finished load is a 200 with totals of 0 (FR-REPORT-01), not a 503.

**Why wal2json and SQL functions, not the replication protocol.** The changes are read in
wal2json format, but through SQL functions (`pg_logical_slot_peek_changes`,
`pg_replication_slot_advance`) rather than the streaming replication protocol, because
psycopg 3 ships no replication-protocol client and psycopg 2 has no wheel for Python 3.15.
`cdc/cdc_worker/source.py` decodes the same wal2json payload (`_decode`), so the choice of
transport does not change what the mirror contains.

**Ordering is what makes a replay safe (FR-CDC-03).** The worker creates the slot **before**
the snapshot (so nothing committed during the load is missed — AT-06), and each batch goes
**peek → apply to MongoDB → advance the slot → save the checkpoint**. A crash anywhere
replays from the last advanced position. The mirror is keyed on the source id (`_id` =
`timesheets.id`) with `replace_one(..., upsert=True)` / `delete_one`, so replaying is
idempotent: no duplicate row and no change to the final result (AT-07, AT-08).

**Only ids are mirrored; names stay in PostgreSQL.** The projection copies the timesheet's
own columns (`user_id`, `project_id`, `work_date`, `activity`, `duration_minutes`, `notes`)
and no user/project names, which PRD §8 explicitly allows ("nama user dan project dapat
dibaca dari PostgreSQL"). `MongoReportSource` resolves the names through the same
repositories the JPQL joins use, so a rename shows up in a MongoDB report at once.

**Friction found while wiring Mongo into Boot 4.**
- The MongoDB properties moved: `spring.mongodb.uri`, **not** `spring.data.mongodb.uri`.
  The old prefix is deprecated at level `error` and **silently ignored at runtime** — the
  client falls back to `mongodb://localhost:27017/` and ignores `MONGO_URI`, with no build
  failure. `AT09MongoReportUnavailableTest` had exactly this bug in its `properties`
  override and only worked after the name was corrected (noted in that class).
- A single `Criteria` key cannot carry two expressions: chaining `and("work_date").gte(..)`
  then a second `and("work_date").lte(..)` throws *"you can't add a second 'work_date'
  expression"*. The two date bounds are chained onto one expression instead
  (`MongoReportSource.criteria`).

**Test-harness note.** The scenario scripts delete every `timesheets` row at the start,
**after** dropping the replication slot, so a scenario starts from the documented empty
seed. Without that, a previous run's rows were copied by the snapshot and AT-06's first
assertion failed (`expected 2, actual 4`). No assertion was weakened to fix it.

**Evidence.** Four scripted runs, all `ALL STEPS PASSED`, in the README
("CDC projection", AT-06..AT-09 step/expected/actual tables); the endpoint half is
`AT09MongoReportTest` (6 tests) and `AT09MongoReportUnavailableTest` (1 test);
`.\mvnw.cmd test` → `Tests run: 66, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

### Pending decisions (PRD is silent — raised, not guessed)

None. The two open points — 403 vs 404 for another user's timesheet by id, and the report's 503 mapping — are decided above (2026-11-24).

## Known limitations

- **CDC (PRD §8) is implemented and opt-in.** `cdc/` mirrors committed timesheets into
  MongoDB and the report can be switched to it with `REPORT_SOURCE=mongo`; the default is
  still PostgreSQL, and every other endpoint reads PostgreSQL regardless. It is a lab
  setup, not a production pipeline: one worker, one slot, no schema-change (DDL) handling,
  and no monitoring beyond `--status`. With the MongoDB source, the report returns 503
  while MongoDB is unreachable or the initial load has not finished.
- **The session store is in-memory** (`HttpSession`). It fits the single-instance lab
  described by the rules; running the backend as more than one instance would need a
  shared session store (JDBC/Redis) so that logout and deactivation stay immediate
  across instances (FR-AUTH-02).
- **The frontend has no automated tests.** `vitest` is deferred to the first frontend
  test; the PRD's acceptance tests (AT-01..AT-10) are API/end-to-end and are covered by the
  backend suite, the scripted CDC runs, plus the HTTP walkthrough in the README.
- **Login has no rate limiting or lockout.** Neither the PRD nor the rules ask for it;
  the generic failure message (FR-AUTH-01) prevents account enumeration but not
  brute force.
- **Deactivated users keep their timesheets** by design (users are deactivated, never
  deleted, FR-AUTH-02); an Admin can still read those entries (PRD §2).
