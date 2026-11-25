import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import type { ReportResponse, UserResponse } from '../../api/types'
import EmptyState from '../../components/EmptyState'
import { useSession } from '../auth/session'
import ProjectSelect from '../projects/ProjectSelect'
import { listUsers } from '../users/api'
import { getReport } from './api'

/**
 * The report screen (FR-REPORT-01/02): totals over a date range and project,
 * shown as the grand total and split per user and project.
 *
 * The user filter is the one role-dependent part. It is rendered only for an
 * Admin, and the backend enforces the same rule — a User has no user filter and
 * their report is scoped to their own entries, so the screen never even offers a
 * control the API would refuse (FR-REPORT-02, project rules: never rely on the
 * UI to enforce a rule).
 */
export default function ReportPage() {
  const { user } = useSession()
  const isAdmin = user?.role === 'ADMIN'

  const [dateFrom, setDateFrom] = useState('')
  const [dateTo, setDateTo] = useState('')
  const [projectId, setProjectId] = useState('')
  const [userId, setUserId] = useState('')
  const [users, setUsers] = useState<UserResponse[]>([])
  const [data, setData] = useState<ReportResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  // The admin user filter needs the account list. Loaded once; a failure just
  // leaves the filter empty ("All users"), which is never fatal to the report.
  useEffect(() => {
    if (!isAdmin) {
      return
    }
    let cancelled = false
    void (async () => {
      try {
        const list = await listUsers()
        if (!cancelled) {
          setUsers(list)
        }
      } catch {
        // The report itself still works; only the optional user filter is empty.
      }
    })()
    return () => {
      cancelled = true
    }
  }, [isAdmin])

  const reload = useCallback(async () => {
    try {
      // `userId` is only ever sent by an Admin; a User's report is scoped to
      // them by the server regardless.
      const result = await getReport({
        dateFrom,
        dateTo,
        projectId,
        userId: isAdmin ? userId : '',
      })
      setError(null)
      setData(result)
    } catch (caught) {
      // A reversed range comes back as 400 with the server's own message; show
      // it instead of restating the rule here.
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    }
  }, [dateFrom, dateTo, projectId, userId, isAdmin])

  useEffect(() => {
    // `reload` sets state only after its `await`, so this cannot cascade
    // synchronously; the lint rule cannot see through the await.
    // eslint-disable-next-line react/set-state-in-effect
    void reload()
  }, [reload])

  // Nothing has arrived and nothing has failed: the request is still in flight.
  const loading = data === null && error === null

  return (
    <section className="page">
      <header className="page__head">
        <div>
          <p className="eyebrow">{isAdmin ? 'Across everyone' : 'Your hours'}</p>
          <h2 className="page__title">Report</h2>
          <p className="page__lede">
            Totals over a date range, grouped by user and project. Both dates count as part of the
            range.
          </p>
        </div>
      </header>

      <div className="filters">
        <div className="field">
          <label className="field__label" htmlFor="report-from">
            From
          </label>
          <input
            className="input"
            id="report-from"
            type="date"
            value={dateFrom}
            onChange={(event) => setDateFrom(event.target.value)}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="report-to">
            To
          </label>
          <input
            className="input"
            id="report-to"
            type="date"
            value={dateTo}
            onChange={(event) => setDateTo(event.target.value)}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="report-project">
            Project
          </label>
          <ProjectSelect id="report-project" value={projectId} onChange={setProjectId} />
        </div>

        {isAdmin && (
          <div className="field">
            <label className="field__label" htmlFor="report-user">
              User
            </label>
            <select
              className="select"
              id="report-user"
              value={userId}
              onChange={(event) => setUserId(event.target.value)}
            >
              <option value="">All users</option>
              {users.map((account) => (
                <option key={account.id} value={String(account.id)}>
                  {account.name} ({account.email})
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {error !== null && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}

      {loading && (
        <div className="card" role="status" aria-busy="true">
          <div className="card__body skeleton-stack">
            <span className="skeleton skeleton--title" style={{ width: '11rem' }} />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="visually-hidden">Loading the report…</span>
          </div>
        </div>
      )}

      {data !== null && (
        <div className="report__summary">
          <span className="report__total">{data.totalHoursMinutes}</span>
          <span className="report__total-label">
            <strong>{data.totalMinutes}</strong> minutes across{' '}
            <strong>{data.totalEntries}</strong> {data.totalEntries === 1 ? 'entry' : 'entries'}
          </span>
        </div>
      )}

      {data !== null && data.items.length === 0 && (
        <EmptyState title="No entries match these filters">
          Widen the date range or clear the project filter to bring totals back.
        </EmptyState>
      )}

      {data !== null && data.items.length > 0 && (
        <div className="data-table__wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>User</th>
                <th>Project</th>
                <th className="num">Entries</th>
                <th className="num">Minutes</th>
                <th className="num">Time</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((row) => (
                <tr key={`${row.userId}-${row.projectId}`}>
                  <td data-label="User">{row.userName}</td>
                  <td data-label="Project">
                    <span className="stamp">{row.projectCode}</span> {row.projectName}
                  </td>
                  <td className="num" data-label="Entries">
                    {row.entryCount}
                  </td>
                  <td className="num" data-label="Minutes">
                    {row.totalMinutes}
                  </td>
                  <td className="num" data-label="Time">
                    <span className="chip--time">{row.totalHoursMinutes}</span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
