import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import type { ReportResponse, UserResponse } from '../../api/types'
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

  return (
    <section className="report">
      <div className="report-header">
        <h2>Report</h2>
      </div>

      <div className="report-filters">
        <label htmlFor="report-from">From</label>
        <input
          id="report-from"
          type="date"
          value={dateFrom}
          onChange={(event) => setDateFrom(event.target.value)}
        />

        <label htmlFor="report-to">To</label>
        <input
          id="report-to"
          type="date"
          value={dateTo}
          onChange={(event) => setDateTo(event.target.value)}
        />

        <label htmlFor="report-project">Project</label>
        <ProjectSelect id="report-project" value={projectId} onChange={setProjectId} />

        {isAdmin && (
          <>
            <label htmlFor="report-user">User</label>
            <select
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
          </>
        )}
      </div>

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      {data === null ? (
        <p>Loading…</p>
      ) : (
        <>
          <p className="report-total">
            Total: <strong>{data.totalMinutes}</strong> minutes ({data.totalHoursMinutes}) across{' '}
            <strong>{data.totalEntries}</strong> {data.totalEntries === 1 ? 'entry' : 'entries'}
          </p>

          {data.items.length === 0 ? (
            <p>No entries match these filters.</p>
          ) : (
            <table className="report-table">
              <thead>
                <tr>
                  <th>User</th>
                  <th>Project</th>
                  <th>Entries</th>
                  <th>Minutes</th>
                  <th>Time</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((row) => (
                  <tr key={`${row.userId}-${row.projectId}`}>
                    <td>{row.userName}</td>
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
    </section>
  )
}
