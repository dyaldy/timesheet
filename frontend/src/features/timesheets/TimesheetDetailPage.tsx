import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { TimesheetResponse } from '../../api/types'
import EmptyState from '../../components/EmptyState'
import TimesheetForm from './TimesheetForm'
import { deleteTimesheet, getTimesheet } from './api'

/**
 * One timesheet entry (FR-TIME-02 read, FR-TIME-03 update, FR-TIME-04 delete).
 *
 * The server decides whether the caller may change the entry and says so with
 * `editable`; this page only renders the edit and delete controls when it is
 * true. An Admin opening someone else's entry therefore sees the record with a
 * note that it is read-only — and the API would refuse a write regardless, so
 * hiding the buttons here is convenience, not the control.
 */
export default function TimesheetDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const [entry, setEntry] = useState<TimesheetResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [confirmingDelete, setConfirmingDelete] = useState(false)
  const [deleting, setDeleting] = useState(false)

  const entryId = Number(id)

  const load = useCallback(async () => {
    try {
      // A 404 (not yours, or gone) and a 403 both surface here as the server's
      // message — the page does not guess which.
      const result = await getTimesheet(entryId)
      setError(null)
      setEntry(result)
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    }
  }, [entryId])

  useEffect(() => {
    // `load` sets state only after its `await`, so this cannot cascade
    // synchronously; the lint rule cannot see through the await.
    // eslint-disable-next-line react/set-state-in-effect
    void load()
  }, [load])

  async function handleDelete() {
    setError(null)
    setDeleting(true)
    try {
      await deleteTimesheet(entryId)
      navigate('/timesheets', { replace: true })
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
      setConfirmingDelete(false)
    } finally {
      setDeleting(false)
    }
  }

  // Nothing loaded and something failed: there is no record to show at all.
  if (error !== null && entry === null) {
    return (
      <section className="page page--centered">
        <EmptyState
          title="This entry is not available"
          variant="muted"
          action={
            <Link className="btn" to="/timesheets">
              Back to timesheets
            </Link>
          }
        >
          {error}
        </EmptyState>
      </section>
    )
  }

  if (entry === null) {
    return (
      <section className="page">
        <div className="card" role="status" aria-busy="true">
          <div className="card__body skeleton-stack">
            <span className="skeleton skeleton--title" style={{ width: '9rem' }} />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="visually-hidden">Loading the entry…</span>
          </div>
        </div>
      </section>
    )
  }

  if (editing) {
    return (
      <section className="page">
        {/* Keyed by id so the form rebuilds from this entry's values if a
            different entry is opened in place. */}
        <TimesheetForm
          key={entry.id}
          entry={entry}
          onSaved={() => {
            setEditing(false)
            void load()
          }}
          onCancel={() => setEditing(false)}
        />
      </section>
    )
  }

  return (
    <section className="page">
      <header className="page__head">
        <div>
          <p className="eyebrow">Entry</p>
          <h2 className="page__title">Entry #{entry.id}</h2>
        </div>
        <div className="page__actions">
          <Link className="btn" to="/timesheets">
            Back to timesheets
          </Link>
        </div>
      </header>

      <div className="card">
        <dl className="detail">
          <dt>Work date</dt>
          <dd>{entry.workDate}</dd>
          <dt>Project</dt>
          <dd>
            <span className="stamp">{entry.projectCode}</span> {entry.projectName}
          </dd>
          <dt>Activity</dt>
          <dd>{entry.activity}</dd>
          <dt>Duration</dt>
          <dd>
            <span className="chip--time">{entry.durationMinutes}</span>{' '}
            {entry.durationMinutes === 1 ? 'minute' : 'minutes'}
          </dd>
          <dt>Notes</dt>
          <dd>{entry.notes ?? '—'}</dd>
        </dl>
      </div>

      {!entry.editable && (
        <p className="notice">
          This entry belongs to another user, so it is read-only. Only the owner can change or
          delete it.
        </p>
      )}

      {error !== null && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}

      {entry.editable && (
        <div className="form-actions">
          <button className="btn" type="button" onClick={() => setEditing(true)}>
            Edit entry
          </button>

          {confirmingDelete ? (
            <>
              <span>Delete this entry?</span>
              <button
                className="btn btn--danger"
                type="button"
                disabled={deleting}
                onClick={() => void handleDelete()}
              >
                {deleting ? 'Deleting…' : 'Yes, delete'}
              </button>
              <button
                className="btn btn--ghost"
                type="button"
                disabled={deleting}
                onClick={() => setConfirmingDelete(false)}
              >
                Keep it
              </button>
            </>
          ) : (
            <button className="btn btn--danger" type="button" onClick={() => setConfirmingDelete(true)}>
              Delete
            </button>
          )}
        </div>
      )}
    </section>
  )
}
