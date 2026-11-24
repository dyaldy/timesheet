import { api } from '../../api/client'
import type {
  PageResponse,
  TimesheetCreateRequest,
  TimesheetResponse,
} from '../../api/types'

/**
 * The timesheet calls (FR-TIME-01/02). Both go through the shared API client,
 * which sends the session cookie and the CSRF header and turns a failure into
 * an `ApiError` (400 / 401 / 403).
 */
const TIMESHEETS_PATH = '/api/timesheets'

/**
 * The filters `GET /api/timesheets` accepts. Everything is optional apart from
 * `page`/`size`; an absent filter is simply left out of the query string so the
 * backend applies no restriction. `dateFrom`/`dateTo` are inclusive.
 */
export interface TimesheetQuery {
  dateFrom?: string
  dateTo?: string
  projectId?: string
  page: number
  size: number
}

/**
 * Reads one page of the caller's own timesheets. The backend scopes the result
 * to the session's user, so there is no user parameter here — a User can never
 * ask for anyone else's entries (FR-TIME-02, FR-REPORT-02).
 */
export function listTimesheets(query: TimesheetQuery): Promise<PageResponse<TimesheetResponse>> {
  const params = new URLSearchParams()
  if (query.dateFrom !== undefined && query.dateFrom !== '') {
    params.set('dateFrom', query.dateFrom)
  }
  if (query.dateTo !== undefined && query.dateTo !== '') {
    params.set('dateTo', query.dateTo)
  }
  if (query.projectId !== undefined && query.projectId !== '') {
    params.set('projectId', query.projectId)
  }
  params.set('page', String(query.page))
  params.set('size', String(query.size))
  return api.get<PageResponse<TimesheetResponse>>(`${TIMESHEETS_PATH}?${params.toString()}`)
}

/** Records the caller's own activity (FR-TIME-01); the owner comes from the session. */
export function createTimesheet(request: TimesheetCreateRequest): Promise<TimesheetResponse> {
  return api.post<TimesheetResponse>(TIMESHEETS_PATH, request)
}
