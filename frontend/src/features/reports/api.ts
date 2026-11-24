import { api } from '../../api/client'
import type { ReportResponse } from '../../api/types'

/**
 * `GET /api/reports/timesheets` (FR-REPORT-01/02). Goes through the shared API
 * client, which sends the session cookie and turns a failure into an `ApiError`
 * (400 for a reversed range, 401 without a session, 403 when a User tries the
 * admin-only user filter).
 */
const REPORT_PATH = '/api/reports/timesheets'

/**
 * The optional filters the report accepts. `dateFrom`/`dateTo` are inclusive;
 * `userId` is the admin-only user filter. An empty string means "not set" and is
 * left out of the query string so the backend applies no restriction.
 */
export interface ReportQuery {
  dateFrom?: string
  dateTo?: string
  projectId?: string
  userId?: string
}

/** Reads the report for the caller, scoped by their role on the server. */
export function getReport(query: ReportQuery): Promise<ReportResponse> {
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
  if (query.userId !== undefined && query.userId !== '') {
    params.set('userId', query.userId)
  }
  const search = params.toString()
  return api.get<ReportResponse>(search === '' ? REPORT_PATH : `${REPORT_PATH}?${search}`)
}
