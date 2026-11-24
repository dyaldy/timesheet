import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { PageResponse, ReportResponse, TimesheetResponse } from '../../api/types'
import { useSession } from '../auth/session'
import { getReport } from '../reports/api'
import { listTimesheets } from '../timesheets/api'

/** How many recent entries the dashboard shows. */
const RECENT_LIMIT = 5

/**
 * Formats a local `Date` as the `YYYY-MM-DD` the API expects.
 *
 * Built from the local parts rather than `toISOString()`, which converts to UTC
 * first and would shift the date by a day for anyone east or west of Greenwich.
 */
function toIsoDate(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

/**
 * The signed-in home (the dashboard).
 *
 * It answers the two questions a returning user has — "how much have I logged
 * this month?" and "what did I last record?" — using only existing endpoints:
 * `GET /api/reports/timesheets` for the monthly totals and `GET
 * /api/timesheets` for the recent entries. Both are scoped to the caller by the
 * server, so the screen never has to police ownership itself (FR-REPORT-02).
 */
export default function DashboardPage() {
  const { user } = useSession()
  const [report, setReport] = useState<ReportResponse | null>(null)
  const [recent, setRecent] = useState<PageResponse<TimesheetResponse> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (user === null) {
      return
    }
    // Ignores the result if the page unmounts while the requests are in flight.
    let cancelled = false

    // The current calendar month, read at fetch time rather than during render,
    // so the impure `new Date()` call stays out of the component body. The
    // report's bounds are inclusive, so both ends belong in the range.
    const now = new Date()
    const dateFrom = toIsoDate(new Date(now.getFullYear(), now.getMonth(), 1))
    const dateTo = toIsoDate(now)
    // An Admin's unfiltered report spans every user, so the admin is scoped to
    // their own id here. A User's report is already scoped to them by the
    // server, and the user filter is refused for a User (FR-REPORT-02).
    const userId = user.role === 'ADMIN' ? String(user.id) : ''

    void (async () => {
      try {
        const [monthly, entries] = await Promise.all([
          getReport({ dateFrom, dateTo, userId }),
          listTimesheets({ page: 0, size: RECENT_LIMIT }),
        ])
        if (!cancelled) {
          setError(null)
          setReport(monthly)
          setRecent(entries)
        }
      } catch (caught) {
        if (!cancelled) {
          setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
        }
      }
    })()

    return () => {
      cancelled = true
    }
  }, [user])

  // `RequireAuth` guarantees a user, but the context type does not know that.
  if (user === null) {
    return null
  }

  const isAdmin = user.role === 'ADMIN'

  return (
    <section className="dashboard">
      <div className="dashboard-header">
        <h2>Welcome back, {user.name}</h2>
        <span className="dashboard-role">{user.role}</span>
      </div>

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      <div className="dashboard-actions">
        <Link className="dashboard-action" to="/timesheets">
          Record time
        </Link>
        <Link className="dashboard-action" to="/reports">
          View report
        </Link>
        {isAdmin && (
          <Link className="dashboard-action" to="/users">
            Manage users
          </Link>
        )}
      </div>

      <div className="dashboard-section">
        <h3>This month</h3>
        {report === null ? (
          <p>Loading…</p>
        ) : (
          <>
            <div className="dashboard-cards">
              <div className="dashboard-card">
                <p className="dashboard-card-value">{report.totalHoursMinutes}</p>
                <p className="dashboard-card-label">Total time (h:mm)</p>
              </div>
              <div className="dashboard-card">
                <p className="dashboard-card-value">{report.totalMinutes}</p>
                <p className="dashboard-card-label">Minutes logged</p>
              </div>
              <div className="dashboard-card">
                <p className="dashboard-card-value">{report.totalEntries}</p>
                <p className="dashboard-card-label">
                  {report.totalEntries === 1 ? 'Entry' : 'Entries'}
                </p>
              </div>
            </div>

            {report.items.length === 0 ? (
              <p>No entries recorded this month yet.</p>
            ) : (
              <table className="dashboard-table">
                <thead>
                  <tr>
                    <th>Project</th>
                    <th>Entries</th>
                    <th>Minutes</th>
                    <th>Time</th>
                  </tr>
                </thead>
                <tbody>
                  {report.items.map((row) => (
                    <tr key={row.projectId}>
                      <td>
                        {row.projectCode} — {row.projectName}
                      </td>
                      <td>{row.entryCount}</td>
                      <td>{row.totalMinutes}</td>
                      <td>{row.totalHoursMinutes}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}
      </div>

      <div className="dashboard-section">
        <h3>Recent entries</h3>
        {recent === null ? (
          <p>Loading…</p>
        ) : recent.items.length === 0 ? (
          <p>You have not recorded any time yet.</p>
        ) : (
          <table className="dashboard-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Project</th>
                <th>Activity</th>
                <th>Minutes</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {recent.items.map((entry) => (
                <tr key={entry.id}>
                  <td>{entry.workDate}</td>
                  <td>
                    {entry.projectCode} — {entry.projectName}
                  </td>
                  <td>{entry.activity}</td>
                  <td>{entry.durationMinutes}</td>
                  <td>
                    <Link className="row-link" to={`/timesheets/${entry.id}`}>
                      View
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </section>
  )
}
