import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { PageResponse, TimesheetResponse } from '../../api/types'
import ProjectSelect from '../projects/ProjectSelect'
import TimesheetForm from './TimesheetForm'
import { listTimesheets } from './api'

/** How many entries a page holds; the backend caps `size` at 100. */
const PAGE_SIZE = 20

/**
 * The timesheet screen (FR-TIME-01/02): record an entry, then see your own
 * entries as a pageable list with date-range and project filters.
 *
 * The list is always scoped to the caller by the backend, so a User never sees
 * another user's entries even if they tamper with the query string.
 */
export default function TimesheetListPage() {
  const [dateFrom, setDateFrom] = useState('')
  const [dateTo, setDateTo] = useState('')
  const [projectId, setProjectId] = useState('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState<PageResponse<TimesheetResponse> | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [showForm, setShowForm] = useState(false)

  const reload = useCallback(async () => {
    try {
      const result = await listTimesheets({ dateFrom, dateTo, projectId, page, size: PAGE_SIZE })
      setError(null)
      setData(result)
    } catch (caught) {
      // A reversed range comes back as 400 with the server's own message; show
      // it instead of restating the rule here.
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    }
  }, [dateFrom, dateTo, projectId, page])

  useEffect(() => {
    // `reload` sets state only after its `await`, so this cannot cascade
    // synchronously; the lint rule cannot see through the await.
    // eslint-disable-next-line react/set-state-in-effect
    void reload()
  }, [reload])

  /** Any filter change resets to the first page, so the offset always makes sense. */
  function changeFilter(apply: () => void) {
    apply()
    setPage(0)
  }

  const totalPages = data?.totalPages ?? 0
  const hasPrev = page > 0
  const hasNext = page + 1 < totalPages

  return (
    <section className="timesheets">
      <div className="timesheets-header">
        <h2>Timesheets</h2>
        <button type="button" onClick={() => setShowForm((open) => !open)}>
          {showForm ? 'Cancel' : 'New entry'}
        </button>
      </div>

      {showForm && (
        <TimesheetForm
          onSaved={() => {
            setShowForm(false)
            void reload()
          }}
          onCancel={() => setShowForm(false)}
        />
      )}

      <div className="timesheet-filters">
        <label htmlFor="filter-from">From</label>
        <input
          id="filter-from"
          type="date"
          value={dateFrom}
          onChange={(event) => changeFilter(() => setDateFrom(event.target.value))}
        />

        <label htmlFor="filter-to">To</label>
        <input
          id="filter-to"
          type="date"
          value={dateTo}
          onChange={(event) => changeFilter(() => setDateTo(event.target.value))}
        />

        <label htmlFor="filter-project">Project</label>
        <ProjectSelect
          id="filter-project"
          value={projectId}
          onChange={(value) => changeFilter(() => setProjectId(value))}
        />
      </div>

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      {data === null ? (
        <p>Loading…</p>
      ) : data.items.length === 0 ? (
        <p>No entries match these filters.</p>
      ) : (
        <table className="timesheet-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Project</th>
              <th>Activity</th>
              <th>Minutes</th>
              <th>Notes</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {data.items.map((entry) => (
              <tr key={entry.id}>
                <td>{entry.workDate}</td>
                <td>
                  {entry.projectCode} — {entry.projectName}
                </td>
                <td>{entry.activity}</td>
                <td>{entry.durationMinutes}</td>
                <td>{entry.notes ?? '—'}</td>
                <td>
                  {/* Every row here is the caller's own, so the entry is always
                      theirs to open; the detail page still asks the server. */}
                  <Link className="row-link" to={`/timesheets/${entry.id}`}>
                    View
                  </Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {data !== null && totalPages > 1 && (
        <div className="timesheet-pagination">
          <button type="button" disabled={!hasPrev} onClick={() => setPage((current) => current - 1)}>
            Previous
          </button>
          <span>
            Page {page + 1} of {totalPages} · {data.totalElements} entries
          </span>
          <button type="button" disabled={!hasNext} onClick={() => setPage((current) => current + 1)}>
            Next
          </button>
        </div>
      )}
    </section>
  )
}
