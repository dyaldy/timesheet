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
