import { useState, type FormEvent } from 'react'
import { ApiError } from '../../api/client'
import type { TimesheetRequest, TimesheetResponse } from '../../api/types'
import ProjectSelect from '../projects/ProjectSelect'
import { createTimesheet, updateTimesheet } from './api'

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

interface TimesheetFormProps {
  /**
   * When present the form edits that entry (FR-TIME-03); when absent it records
   * a new one (FR-TIME-01). A PUT is a full replacement, so both modes show and
   * send the same fields — only the title, the call and the button label differ.
   */
  entry?: TimesheetResponse
  /** Called after a successful save so the caller can reload or navigate away. */
  onSaved: () => void
  /** Called when the user backs out, so a host that shows the form can hide it. */
  onCancel?: () => void
}

/**
 * The entry form (FR-TIME-01 create, FR-TIME-03 update): work date, project,
 * activity, duration in minutes, and optional notes.
 *
 * Validation runs on submit so the user sees every problem at once, each next
 * to its own field, rather than one server round-trip at a time.
 */
export default function TimesheetForm({ entry, onSaved, onCancel }: TimesheetFormProps) {
  const editing = entry !== undefined
  const [workDate, setWorkDate] = useState(entry?.workDate ?? '')
  const [projectId, setProjectId] = useState(entry !== undefined ? String(entry.projectId) : '')
  const [activity, setActivity] = useState(entry?.activity ?? '')
  const [duration, setDuration] = useState(entry !== undefined ? String(entry.durationMinutes) : '')
  const [notes, setNotes] = useState(entry?.notes ?? '')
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

    const request: TimesheetRequest = {
      workDate,
      projectId: Number(projectId),
      activity: activity.trim(),
      durationMinutes: Number(duration),
      notes: notes.trim() === '' ? undefined : notes.trim(),
    }

    setSubmitting(true)
    try {
      if (editing) {
        await updateTimesheet(entry.id, request)
      } else {
        await createTimesheet(request)
      }
      onSaved()
    } catch (caught) {
      // Well-formed but refused by the server (an inactive project, an entry that
      // is not yours — 403): show its message rather than inventing a rule here.
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className="timesheet-form" onSubmit={(event) => void handleSubmit(event)} noValidate>
      <h3>{editing ? 'Edit entry' : 'New entry'}</h3>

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

      <div className="timesheet-form-actions">
        <button type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : editing ? 'Save changes' : 'Save entry'}
        </button>
        {/* A host that only shows the form while needed (the list) passes
            `onCancel`; the detail page always shows it, so it does not. */}
        {onCancel !== undefined && (
          <button type="button" onClick={onCancel} disabled={submitting}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
