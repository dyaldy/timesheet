import { useState, type FormEvent } from 'react'
import { ApiError } from '../../api/client'
import type { Role } from '../../api/types'
import { createUser } from './api'

/**
 * The "new account" form (FR-USER-01): name, email, initial password, role.
 *
 * The 409 for a duplicate email is shown with the backend's message, so the
 * admin is told the address is taken without the page inventing its own rule;
 * the same is true for a 400 on an invalid field.
 */
export default function UserCreateForm({ onCreated }: { onCreated: () => void }) {
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [role, setRole] = useState<Role>('USER')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await createUser({ name, email, password, role })
      onCreated()
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className="form form-card card" onSubmit={(event) => void handleSubmit(event)} noValidate>
      <h3 className="card__title">New user</h3>

      <div className="field">
        <label className="field__label" htmlFor="new-name">
          Name
        </label>
        <input
          className="input"
          id="new-name"
          value={name}
          onChange={(event) => setName(event.target.value)}
          required
        />
      </div>

      <div className="field">
        <label className="field__label" htmlFor="new-email">
          Email
        </label>
        <input
          className="input"
          id="new-email"
          type="email"
          autoComplete="off"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          required
        />
      </div>

      <div className="field">
        <label className="field__label" htmlFor="new-password">
          Initial password
        </label>
        <input
          className="input"
          id="new-password"
          type="password"
          autoComplete="new-password"
          aria-describedby="new-password-hint"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />
        <p className="field__hint" id="new-password-hint">
          The admin sets the first password; the account holder can change it later.
        </p>
      </div>

      <div className="field">
        <label className="field__label" htmlFor="new-role">
          Role
        </label>
        <select
          className="select"
          id="new-role"
          value={role}
          onChange={(event) => setRole(event.target.value as Role)}
        >
          <option value="USER">USER</option>
          <option value="ADMIN">ADMIN</option>
        </select>
      </div>

      {error !== null && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}

      <div className="form-actions">
        <button className="btn btn--primary" type="submit" disabled={submitting}>
          {submitting ? 'Creating…' : 'Create user'}
        </button>
      </div>
    </form>
  )
}
