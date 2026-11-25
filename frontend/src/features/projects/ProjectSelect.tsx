import { useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import type { ProjectResponse } from '../../api/types'
import { listProjects } from './api'

interface ProjectSelectProps {
  id: string
  /** The selected project id as a string, or `''` before one is chosen. */
  value: string
  onChange: (value: string) => void
  disabled?: boolean
  /** Marks the control invalid for assistive tech (FR-TIME-01). */
  invalid?: boolean
  /** Id of the message describing the field, so the error is announced with it. */
  describedBy?: string
  /** Defaults to the shared `.select` styling; callers may add a size modifier. */
  className?: string
}

/**
 * The project picker the timesheet form uses (PRD section 4: the user picks an
 * active project). It loads the active projects once and renders them as
 * options; the caller owns the selected value, so the form stays a controlled
 * component.
 *
 * A failed load is shown next to the field rather than swallowed — an empty
 * select would otherwise look like "no projects exist".
 */
export default function ProjectSelect({
  id,
  value,
  onChange,
  disabled = false,
  invalid = false,
  describedBy,
  className = 'select',
}: ProjectSelectProps) {
  const [projects, setProjects] = useState<ProjectResponse[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    // Ignores the result if the field unmounts while the request is in flight.
    let cancelled = false
    void (async () => {
      try {
        const list = await listProjects()
        if (!cancelled) {
          setProjects(list)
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
  }, [])

  if (error !== null) {
    return (
      <p className="field-error" role="alert">
        {error}
      </p>
    )
  }

  return (
    <select
      className={className}
      id={id}
      value={value}
      disabled={disabled || projects === null}
      aria-invalid={invalid ? true : undefined}
      aria-describedby={describedBy}
      onChange={(event) => onChange(event.target.value)}
    >
      <option value="">{projects === null ? 'Loading…' : 'Select a project'}</option>
      {(projects ?? []).map((project) => (
        <option key={project.id} value={String(project.id)}>
          {project.code} — {project.name}
        </option>
      ))}
    </select>
  )
}
