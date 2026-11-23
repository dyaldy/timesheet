# Project rules: Timesheet app

## Source of truth
- Requirements are in docs/PRD.md. If a request conflicts with the PRD, say so
  instead of silently choosing one.
- Reference PRD IDs (FR-xxx, AT-xx) in commit messages, test names, and summaries.
- Where the PRD is silent (e.g. 403 vs 404 on another user's entry, the error
  status for an inactive login), don't guess. Ask me; I'll record the decision
  in docs/decisions.md.
- Out of scope: approval flow, payroll, work calendar, HR integration, SSO,
  production deployment, daily hour limits, past-date restrictions, schedule
  conflicts, overtime rules.
- CDC/MongoDB is optional. Do not start it until I ask.

## Stack
- Frontend: React + TypeScript (strict mode, no `any`).
- Backend: Java with Spring Boot or Quarkus (framework not yet chosen; see
  docs/decisions.md). Maven or Gradle, pin versions. Don't write framework-specific
  code until I confirm the choice.
- Database: PostgreSQL. Schema changes only through Flyway migrations. Never edit
  an already-applied migration; add a new one.

## Backend architecture
- Three layers, no skipping:
  - Presentation/API: controllers, request/response DTOs, input structure
    validation, HTTP status codes. No business logic, no repository calls.
  - Service/Logic: business rules, permission checks, transactions.
  - Persistence: entities and repositories only.
- Never return entities from controllers; use DTOs. Never expose password_hash.
- Authorization is checked in the Service layer on every operation, in addition
  to route-level security. Never rely on UI hiding.
- Auth uses a server-side session. Document the mechanism in the README.

## Business rules (the PRD's easy-to-miss points)
- Timesheet owner = authenticated user's ID from the session. Never read user_id
  from the request body.
- Admin may READ other users' timesheets and reports. Admin may NOT update or
  delete them; only the owner can.
- A User can never access another user's data through the list, the detail
  endpoint, or a user filter on the report. Admin may filter the report by user.
- duration_minutes: positive integer only. Reject empty, 0, negative, decimals.
  Validate in frontend and backend, plus a DB CHECK constraint.
- Timesheets may only reference active projects. work_date format is YYYY-MM-DD.
- date_from / date_to are inclusive. Reject date_from > date_to with 400.
- Report totals are computed with SUM(duration_minutes) over entries matching the
  filters and the caller's permissions. Never store or cache totals. Return
  minutes and hours-minutes. Empty result = total 0 and an empty list, not an error.
- Deactivated users cannot log in and lose access on their next request. Users
  are deactivated, never deleted; their timesheets stay linked.
- PATCH /api/users/{id} changes only name, role, and status.
- Login failure returns the same message for unknown email and wrong password.
- Use the framework's password hashing (BCrypt). Never store or log plaintext
  passwords.

## HTTP status codes
- 200 read/login/update, 201 created, 204 delete/logout, 400 invalid input,
  401 unauthenticated, 403 forbidden, 404 not found, 409 duplicate email,
  503 report data source unavailable or not ready.

## Security and config
- ORM or parameterized queries only. No string-concatenated SQL.
- All config via environment variables. Provide .env.example with fake values.
  Never commit .env or real credentials.
- Error responses must not include stack traces, credentials, or other users' data.
- Use fictional data only (seed, tests, docs).

## Testing
- Every endpoint gets automated tests for the success path and at least one
  failure path (400/401/403/404 as applicable).
- Name tests after PRD IDs, e.g. AT03_rejects_zero_duration.
- Never weaken or delete a failing test to make it pass. Tell me what failed.
- Never claim something was tested unless you actually ran it. Show the command
  and its output.

## How to work with me
- Make small changes, one feature at a time. Don't refactor unrelated files.
- Before generating code for a feature, state your plan and the files you'll touch.
- After finishing, summarize: files changed, PRD IDs covered, assumptions, and
  how I can verify it manually.
- Explain non-obvious choices in plain language; I must explain this code in review.
- If unsure about a requirement, ask instead of guessing.