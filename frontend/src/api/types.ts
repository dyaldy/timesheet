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
