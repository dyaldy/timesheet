/** The two roles from PRD section 2, spelled as the API spells them. */
export type Role = 'ADMIN' | 'USER'

/**
 * The caller's own profile: the body of `GET /api/me` and of a successful
 * login. It never contains the password hash.
 */
export interface MeResponse {
  id: number
  name: string
  email: string
  role: Role
}

/** Body of `POST /api/auth/login`. */
export interface LoginRequest {
  email: string
  password: string
}

/**
 * The API spelling of the boolean `active` column, decided in
 * `docs/decisions.md` (2026-11-23): the schema keeps `active`, the wire uses
 * `status`.
 */
export type UserStatus = 'ACTIVE' | 'INACTIVE'

/** One account as the admin API exposes it (never a password hash). */
export interface UserResponse {
  id: number
  name: string
  email: string
  role: Role
  status: UserStatus
}

/** Body of `POST /api/users` — admin creates an account (FR-USER-01). */
export interface UserCreateRequest {
  name: string
  email: string
  password: string
  role: Role
}

/**
 * Body of `PATCH /api/users/{id}` (FR-USER-02). Only these three fields are
 * patchable; an absent field is left unchanged.
 */
export interface UserPatchRequest {
  name?: string
  role?: Role
  status?: UserStatus
}

/**
 * One project as `GET /api/projects` exposes it (PRD section 4). Only the
 * active projects are returned, so there is no `active` field.
 */
export interface ProjectResponse {
  id: number
  code: string
  name: string
}

/**
 * One timesheet entry as `GET /api/timesheets` and `GET /api/timesheets/{id}`
 * expose it (FR-TIME-02). The project is flattened to its code and name so the
 * list needs no second call. `durationMinutes` is a whole number of minutes;
 * `notes` is `null` when the entry has none.
 *
 * `editable` is false only when the caller may read the entry but not change it
 * — an Admin looking at another user's entry (FR-TIME-03/04). The server decides
 * this, so the ownership rule is not duplicated on the client; the UI merely
 * hides the edit and delete controls when it is false.
 */
export interface TimesheetResponse {
  id: number
  workDate: string
  projectId: number
  projectCode: string
  projectName: string
  activity: string
  durationMinutes: number
  notes: string | null
  editable: boolean
}

/**
 * Body of both `POST /api/timesheets` (FR-TIME-01) and `PUT
 * /api/timesheets/{id}` (FR-TIME-03) — a PUT is a full replacement, so the same
 * fields. The owner is taken from the session by the backend, so — by design —
 * there is no user id here.
 */
export interface TimesheetRequest {
  workDate: string
  projectId: number
  activity: string
  durationMinutes: number
  notes?: string
}

/**
 * The shape every paginated list endpoint returns. `page` is zero-based and
 * `items` is never `null` — an empty result is an empty list, not an error.
 */
export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/**
 * One (user, project) group of the report (`GET /api/reports/timesheets`,
 * FR-REPORT-01): how many entries the caller may see and how long they add up
 * to, in both minutes and the `h:mm` display form.
 */
export interface ReportRow {
  userId: number
  userName: string
  projectId: number
  projectCode: string
  projectName: string
  entryCount: number
  totalMinutes: number
  totalHoursMinutes: string
}

/**
 * The body of `GET /api/reports/timesheets` (FR-REPORT-01/02). The grand total
 * sits alongside the per-(user, project) `items`; an empty result is totals of
 * `0`, `"0:00"`, and an empty list — never an error. The server scopes the rows
 * to the caller's role, so a User only ever sees their own totals.
 */
export interface ReportResponse {
  totalEntries: number
  totalMinutes: number
  totalHoursMinutes: string
  items: ReportRow[]
}
