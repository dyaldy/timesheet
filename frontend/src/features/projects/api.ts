import { api } from '../../api/client'
import type { ProjectResponse } from '../../api/types'

/**
 * `GET /api/projects` (PRD section 4): the active projects a timesheet may
 * reference. Goes through the shared API client, which sends the session cookie
 * and turns a failure (401 without a session) into an `ApiError`.
 */
const PROJECTS_PATH = '/api/projects'

export function listProjects(): Promise<ProjectResponse[]> {
  return api.get<ProjectResponse[]>(PROJECTS_PATH)
}
