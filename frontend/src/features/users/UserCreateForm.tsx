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
    <form className="user-form" onSubmit={(event) => void handleSubmit(event)} noValidate>
      <h3>New user</h3>

      <label htmlFor="new-name">Name</label>
      <input id="new-name" value={name} onChange={(event) => setName(event.target.value)} required />

      <label htmlFor="new-email">Email</label>
      <input
        id="new-email"
        type="email"
        autoComplete="off"
        value={email}
        onChange={(event) => setEmail(event.target.value)}
        required
      />

      <label htmlFor="new-password">Initial password</label>
      <input
        id="new-password"
        type="password"
        autoComplete="new-password"
        value={password}
        onChange={(event) => setPassword(event.target.value)}
        required
      />

      <label htmlFor="new-role">Role</label>
      <select id="new-role" value={role} onChange={(event) => setRole(event.target.value as Role)}>
        <option value="USER">USER</option>
        <option value="ADMIN">ADMIN</option>
      </select>

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      <button type="submit" disabled={submitting}>
        {submitting ? 'Creating…' : 'Create user'}
      </button>
    </form>
  )
}
