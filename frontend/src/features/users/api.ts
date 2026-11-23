import { api } from '../../api/client'
import type { UserCreateRequest, UserPatchRequest, UserResponse } from '../../api/types'

/**
 * The user-management calls (FR-USER-01/02). Every one of them goes through the
 * shared API client, which adds the session cookie and the CSRF header and turns
 * a failure into an `ApiError` (400 / 401 / 403 / 404 / 409).
 */
const USERS_PATH = '/api/users'

export function listUsers(): Promise<UserResponse[]> {
  return api.get<UserResponse[]>(USERS_PATH)
}

export function createUser(request: UserCreateRequest): Promise<UserResponse> {
  return api.post<UserResponse>(USERS_PATH, request)
}

export function patchUser(id: number, request: UserPatchRequest): Promise<UserResponse> {
  return api.patch<UserResponse>(`${USERS_PATH}/${id}`, request)
}
