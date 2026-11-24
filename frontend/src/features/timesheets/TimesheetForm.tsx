import { useState, type FormEvent } from 'react'
import { ApiError } from '../../api/client'
import ProjectSelect from '../projects/ProjectSelect'
import { createTimesheet } from './api'

/** Which field each message belongs to (FR-TIME-01: an error on the field itself). */
interface FieldErrors {
  workDate?: string
  projectId?: string
  activity?: string
  durationMinutes?: string
}

/**
 * The exact duration rule from the PRD (section 4): a positive whole number of
 * minutes — never empty, 0, negative or fractional. The backend re-checks the
 * same rule and the DB carries a CHECK constraint, so this message is the
 * earliest of three layers, not the only one.
 */
const DURATION_ERROR = 'Enter a whole number of minutes greater than 0'

/**
 * The "new entry" form (FR-TIME-01): work date, project, activity, duration in
 * minutes, and optional notes. On success it hands control back to the list,
 * which reloads.
 *
 * Validation runs on submit so the user sees every problem at once, each next
 * to its own field, rather than one server round-trip at a time.
 */
export default function TimesheetForm({ onCreated }: { onCreated: () => void }) {
  const [workDate, setWorkDate] = useState('')
  const [projectId, setProjectId] = useState('')
  const [activity, setActivity] = useState('')
  const [duration, setDuration] = useState('')
  const [notes, setNotes] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  /** Checks the client-side rules and returns the messages keyed by field. */
  function validate(): FieldErrors {
    const errors: FieldErrors = {}
    if (workDate === '') {
      errors.workDate = 'Pick a work date'
    }
    if (projectId === '') {
      errors.projectId = 'Pick a project'
    }
    if (activity.trim() === '') {
      errors.activity = 'Describe the activity'
    }
    // Digits only, so "90" passes but "", "0", "-5" and "1.5" do not.
    if (!/^\d+$/.test(duration) || Number(duration) <= 0) {
      errors.durationMinutes = DURATION_ERROR
    }
    return errors
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)

    const errors = validate()
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) {
      return
    }

    setSubmitting(true)
    try {
      await createTimesheet({
        workDate,
        projectId: Number(projectId),
        activity: activity.trim(),
        durationMinutes: Number(duration),
        notes: notes.trim() === '' ? undefined : notes.trim(),
      })
      onCreated()
    } catch (caught) {
      // Well-formed but refused by the server (an inactive project, a reversed
      // range): show its message rather than inventing a rule here.
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className="timesheet-form" onSubmit={(event) => void handleSubmit(event)} noValidate>
      <h3>New entry</h3>

      <label htmlFor="ts-date">Work date</label>
      <input
        id="ts-date"
        type="date"
        value={workDate}
        aria-invalid={fieldErrors.workDate !== undefined}
        onChange={(event) => setWorkDate(event.target.value)}
      />
      {fieldErrors.workDate !== undefined && <p className="field-error">{fieldErrors.workDate}</p>}

      <label htmlFor="ts-project">Project</label>
      <ProjectSelect id="ts-project" value={projectId} onChange={setProjectId} />
      {fieldErrors.projectId !== undefined && <p className="field-error">{fieldErrors.projectId}</p>}

      <label htmlFor="ts-activity">Activity</label>
      <input
        id="ts-activity"
        maxLength={200}
        value={activity}
        aria-invalid={fieldErrors.activity !== undefined}
        onChange={(event) => setActivity(event.target.value)}
      />
      {fieldErrors.activity !== undefined && <p className="field-error">{fieldErrors.activity}</p>}

      <label htmlFor="ts-duration">Duration (minutes)</label>
      <input
        id="ts-duration"
        inputMode="numeric"
        value={duration}
        aria-invalid={fieldErrors.durationMinutes !== undefined}
        onChange={(event) => setDuration(event.target.value)}
      />
      {fieldErrors.durationMinutes !== undefined && (
        <p className="field-error">{fieldErrors.durationMinutes}</p>
      )}

      <label htmlFor="ts-notes">Notes (optional)</label>
      <textarea
        id="ts-notes"
        rows={2}
        maxLength={1000}
        value={notes}
        onChange={(event) => setNotes(event.target.value)}
      />

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      <button type="submit" disabled={submitting}>
        {submitting ? 'Saving…' : 'Save entry'}
      </button>
    </form>
  )
}
