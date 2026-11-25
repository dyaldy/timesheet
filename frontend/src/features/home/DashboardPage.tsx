import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { PageResponse, ReportResponse, TimesheetResponse } from '../../api/types'
import EmptyState from '../../components/EmptyState'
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

/** One project's share of the month as a percentage width for its meter. */
function shareOfMonth(minutes: number, monthTotal: number): number {
  if (monthTotal <= 0) {
    return 0
  }
  return Math.round((minutes / monthTotal) * 100)
}

/**
 * The signed-in home (the dashboard).
 *
 * It answers the two questions a returning user has — "how much have I logged
 * this month?" and "what did I last record?" — using only existing endpoints:
 * `GET /api/reports/timesheets` for the monthly totals and `GET
 * /api/timesheets` for the recent entries. Both are scoped to the caller by the
 * server, so the screen never has to police ownership itself (FR-REPORT-02).
 *
 * A project's share of the month is drawn before any number is read, which is
 * why the per-project rows carry a meter rather than only a figure.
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
  // Nothing has loaded and nothing has failed: the request is still in flight.
  const loading = report === null && error === null

  return (
    <section className="page">
      <header className="page__head">
        <div>
          <p className="eyebrow">Dashboard</p>
          <h2 className="page__title">Welcome back, {user.name}</h2>
          <p className="page__lede">
            A snapshot of your hours this month, next to the entries you logged most recently.
          </p>
        </div>
        <div className="page__actions">
          <Link className="btn btn--primary" to="/timesheets">
            Record time
          </Link>
          <Link className="btn" to="/reports">
            View report
          </Link>
          {isAdmin && (
            <Link className="btn" to="/users">
              Manage users
            </Link>
          )}
        </div>
      </header>

      {error !== null && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}

      {report !== null && (
        <div className="stat-grid">
          <div className="stat">
            <span className="stat__label">Total time</span>
            <span className="stat__value stat__value--accent">{report.totalHoursMinutes}</span>
            <span className="stat__hint">hours and minutes</span>
          </div>
          <div className="stat">
            <span className="stat__label">Minutes logged</span>
            <span className="stat__value">{report.totalMinutes}</span>
            <span className="stat__hint">this calendar month</span>
          </div>
          <div className="stat">
            <span className="stat__label">{report.totalEntries === 1 ? 'Entry' : 'Entries'}</span>
            <span className="stat__value">{report.totalEntries}</span>
            <span className="stat__hint">recorded this month</span>
          </div>
        </div>
      )}

      {loading && (
        <div className="stat-grid" role="status" aria-busy="true">
          {[0, 1, 2].map((slot) => (
            <div className="stat" key={slot}>
              <span className="skeleton skeleton--line" style={{ width: '6rem' }} />
              <span className="skeleton skeleton--title" style={{ width: '7.5rem', height: '2rem' }} />
            </div>
          ))}
          <span className="visually-hidden">Loading this month's totals…</span>
        </div>
      )}

      {report !== null && report.items.length === 0 && (
        <EmptyState
          title="No time logged this month"
          action={
            <Link className="btn btn--primary" to="/timesheets">
              Record your first entry
            </Link>
          }
        >
          Each project you record time against will show its share of the month here.
        </EmptyState>
      )}

      {report !== null && report.items.length > 0 && (
        <section className="card">
          <div className="card__head">
            <h3 className="card__title">This month, by project</h3>
            <span className="eyebrow">Share of the month</span>
          </div>
          <div className="project-list">
            {report.items.map((row) => (
              <div className="project-row" key={row.projectId}>
                <span className="project-row__name">
                  <span className="stamp">{row.projectCode}</span> {row.projectName}
                </span>
                <span className="project-row__meta">
                  {row.entryCount} {row.entryCount === 1 ? 'entry' : 'entries'} · {row.totalMinutes}{' '}
                  min
                  <span className="meter">
                    <span
                      className="meter__fill"
                      style={{ width: `${shareOfMonth(row.totalMinutes, report.totalMinutes)}%` }}
                    />
                  </span>
                </span>
                <span className="project-row__time">{row.totalHoursMinutes}</span>
              </div>
            ))}
          </div>
        </section>
      )}

      {loading && (
        <div className="card" role="status" aria-busy="true">
          <div className="card__body skeleton-stack">
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="visually-hidden">Loading your recent entries…</span>
          </div>
        </div>
      )}

      {recent !== null && recent.items.length === 0 && (
        <EmptyState title="Nothing recorded yet">
          Your entries will appear here as soon as you record the first one.
        </EmptyState>
      )}

      {recent !== null && recent.items.length > 0 && (
        <section className="card">
          <div className="card__head">
            <h3 className="card__title">Recent entries</h3>
            <Link className="row-link" to="/timesheets">
              All timesheets
            </Link>
          </div>
          <div className="data-table__wrap data-table__wrap--flush">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Project</th>
                  <th>Activity</th>
                  <th className="num">Minutes</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {recent.items.map((entry) => (
                  <tr key={entry.id}>
                    <td data-label="Date">{entry.workDate}</td>
                    <td data-label="Project">
                      <span className="stamp">{entry.projectCode}</span> {entry.projectName}
                    </td>
                    <td data-label="Activity">{entry.activity}</td>
                    <td className="num" data-label="Minutes">
                      <span className="chip--time">{entry.durationMinutes}</span>
                    </td>
                    <td>
                      <Link className="row-link" to={`/timesheets/${entry.id}`}>
                        View
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </section>
  )
}
