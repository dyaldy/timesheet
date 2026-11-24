import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { TimesheetResponse } from '../../api/types'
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

  if (error !== null && entry === null) {
    return (
      <section className="timesheet-detail">
        <p className="form-error" role="alert">
          {error}
        </p>
        <Link to="/timesheets">Back to timesheets</Link>
      </section>
    )
  }

  if (entry === null) {
    return <p>Loading…</p>
  }

  if (editing) {
    return (
      <section className="timesheet-detail">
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
    <section className="timesheet-detail">
      <div className="timesheets-header">
        <h2>Entry #{entry.id}</h2>
        <Link to="/timesheets">Back to timesheets</Link>
      </div>

      <dl className="timesheet-fields">
        <dt>Work date</dt>
        <dd>{entry.workDate}</dd>
        <dt>Project</dt>
        <dd>
          {entry.projectCode} — {entry.projectName}
        </dd>
        <dt>Activity</dt>
        <dd>{entry.activity}</dd>
        <dt>Duration</dt>
        <dd>{entry.durationMinutes} minutes</dd>
        <dt>Notes</dt>
        <dd>{entry.notes ?? '—'}</dd>
      </dl>

      {!entry.editable && (
        <p className="timesheet-readonly-note">
          This entry belongs to another user, so it is read-only. Only the owner can change or
          delete it.
        </p>
      )}

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      {entry.editable && (
        <div className="timesheet-detail-actions">
          <button type="button" onClick={() => setEditing(true)}>
            Edit
          </button>

          {confirmingDelete ? (
            <>
              <span>Delete this entry?</span>
              <button type="button" disabled={deleting} onClick={() => void handleDelete()}>
                {deleting ? 'Deleting…' : 'Yes, delete'}
              </button>
              <button type="button" disabled={deleting} onClick={() => setConfirmingDelete(false)}>
                Cancel
              </button>
            </>
          ) : (
            <button type="button" onClick={() => setConfirmingDelete(true)}>
              Delete
            </button>
          )}
        </div>
      )}
    </section>
  )
}
