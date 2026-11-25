import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { PageResponse, TimesheetResponse } from '../../api/types'
import EmptyState from '../../components/EmptyState'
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

  function clearFilters() {
    changeFilter(() => {
      setDateFrom('')
      setDateTo('')
      setProjectId('')
    })
  }

  const totalPages = data?.totalPages ?? 0
  const hasPrev = page > 0
  const hasNext = page + 1 < totalPages
  const filtered = dateFrom !== '' || dateTo !== '' || projectId !== ''
  // Nothing has arrived and nothing has failed: the request is still in flight.
  const loading = data === null && error === null

  return (
    <section className="page">
      <header className="page__head">
        <div>
          <p className="eyebrow">Your ledger</p>
          <h2 className="page__title">Timesheets</h2>
          <p className="page__lede">
            Every entry you record, newest first. Narrow the list by date or project.
          </p>
        </div>
        <div className="page__actions">
          <button
            className="btn btn--primary"
            type="button"
            onClick={() => setShowForm((open) => !open)}
          >
            {showForm ? 'Close form' : 'New entry'}
          </button>
        </div>
      </header>

      {showForm && (
        <TimesheetForm
          onSaved={() => {
            setShowForm(false)
            void reload()
          }}
          onCancel={() => setShowForm(false)}
        />
      )}

      <div className="filters">
        <div className="field">
          <label className="field__label" htmlFor="filter-from">
            From
          </label>
          <input
            className="input"
            id="filter-from"
            type="date"
            value={dateFrom}
            onChange={(event) => changeFilter(() => setDateFrom(event.target.value))}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="filter-to">
            To
          </label>
          <input
            className="input"
            id="filter-to"
            type="date"
            value={dateTo}
            onChange={(event) => changeFilter(() => setDateTo(event.target.value))}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="filter-project">
            Project
          </label>
          <ProjectSelect
            id="filter-project"
            value={projectId}
            onChange={(value) => changeFilter(() => setProjectId(value))}
          />
        </div>

        {filtered && (
          <button className="btn btn--ghost filters__reset" type="button" onClick={clearFilters}>
            Clear filters
          </button>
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
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="visually-hidden">Loading your entries…</span>
          </div>
        </div>
      )}

      {data !== null && data.items.length === 0 && (
        <EmptyState
          title="No entries match these filters"
          action={
            filtered ? (
              <button className="btn" type="button" onClick={clearFilters}>
                Clear filters
              </button>
            ) : (
              <button className="btn btn--primary" type="button" onClick={() => setShowForm(true)}>
                Record an entry
              </button>
            )
          }
        >
          {filtered
            ? 'Try a wider date range, or clear the filters to see everything.'
            : 'Your ledger is still blank — record the first entry to fill it in.'}
        </EmptyState>
      )}

      {data !== null && data.items.length > 0 && (
        <div className="data-table__wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Project</th>
                <th>Activity</th>
                <th className="num">Minutes</th>
                <th>Notes</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {data.items.map((entry) => (
                <tr key={entry.id}>
                  <td data-label="Date">{entry.workDate}</td>
                  <td data-label="Project">
                    <span className="stamp">{entry.projectCode}</span> {entry.projectName}
                  </td>
                  <td data-label="Activity">{entry.activity}</td>
                  <td className="num" data-label="Minutes">
                    <span className="chip--time">{entry.durationMinutes}</span>
                  </td>
                  <td data-label="Notes">{entry.notes ?? '—'}</td>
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
        </div>
      )}

      {data !== null && totalPages > 1 && (
        <nav className="pagination" aria-label="Entries pages">
          <button
            className="btn btn--sm"
            type="button"
            disabled={!hasPrev}
            onClick={() => setPage((current) => current - 1)}
          >
            Previous
          </button>
          <span className="pagination__status">
            Page {page + 1} of {totalPages} · {data.totalElements} entries
          </span>
          <button
            className="btn btn--sm"
            type="button"
            disabled={!hasNext}
            onClick={() => setPage((current) => current + 1)}
          >
            Next
          </button>
        </nav>
      )}
    </section>
  )
}
