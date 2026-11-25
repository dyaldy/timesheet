import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { ApiError } from '../../api/client'
import Logo from '../../components/Logo'
import { useSession } from './session'

/**
 * The login form (FR-AUTH-01).
 *
 * A failure is shown with whatever message the backend returned. That is
 * deliberate: the backend answers unknown email, wrong password and inactive
 * account with the same 401 body, so the page never reveals which one it was.
 */
export default function LoginPage() {
  const { status, login } = useSession()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  // Reaching /login while already signed in is a bounce, not a second login.
  if (status === 'authenticated') {
    return <Navigate to="/dashboard" replace />
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(email, password)
      navigate('/dashboard', { replace: true })
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="auth">
      <div className="auth__card">
        <Link className="auth__brand" to="/">
          <Logo className="app-brand__mark" />
          Timesheet
        </Link>

        <h1 className="auth__title">Sign in</h1>
        <p className="auth__lede">Pick up where you left off.</p>

        <form className="form auth__form" onSubmit={(event) => void handleSubmit(event)} noValidate>
          <div className="field">
            <label className="field__label" htmlFor="email">
              Email
            </label>
            <input
              className="input"
              id="email"
              name="email"
              type="email"
              autoComplete="username"
              required
              value={email}
              onChange={(event) => setEmail(event.target.value)}
            />
          </div>

          <div className="field">
            <label className="field__label" htmlFor="password">
              Password
            </label>
            <input
              className="input"
              id="password"
              name="password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
          </div>

          {error !== null && (
            <div className="notice notice--error" role="alert">
              <span className="notice__body">{error}</span>
            </div>
          )}

          <button className="btn btn--primary btn--block" type="submit" disabled={submitting}>
            {submitting ? 'Signing in…' : 'Sign in'}
          </button>
        </form>

        <p className="auth__meta">Accounts are created by an administrator.</p>
      </div>
    </main>
  )
}
