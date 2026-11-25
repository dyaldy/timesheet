import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../../api/client'
import type { LoginRequest, MeResponse } from '../../api/types'
import Logo from '../../components/Logo'
import { SessionContext, type SessionValue } from './session'

type SessionState =
  | { status: 'loading' }
  | { status: 'anonymous' }
  | { status: 'authenticated'; user: MeResponse }

const ME_PATH = '/api/me'
const LOGIN_PATH = '/api/auth/login'
const LOGOUT_PATH = '/api/auth/logout'

/**
 * Resolves who is signed in before anything else renders.
 *
 * The bootstrap `GET /api/me` is also what makes login possible: the request
 * passes through Spring Security's CSRF filter, which writes the readable
 * `XSRF-TOKEN` cookie the API client echoes on the login POST. So the app is
 * held on a loading surface until that call settles.
 */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<SessionState>({ status: 'loading' })

  useEffect(() => {
    let cancelled = false

    async function loadCurrentUser() {
      try {
        const user = await api.get<MeResponse>(ME_PATH)
        if (!cancelled) {
          setState({ status: 'authenticated', user })
        }
      } catch {
        // 401 is the normal "not signed in" answer; any other failure (backend
        // not reachable) leaves the app anonymous too, and the login attempt
        // surfaces the real error.
        if (!cancelled) {
          setState({ status: 'anonymous' })
        }
      }
    }

    void loadCurrentUser()
    return () => {
      cancelled = true
    }
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    const credentials: LoginRequest = { email, password }
    const user = await api.post<MeResponse>(LOGIN_PATH, credentials)
    setState({ status: 'authenticated', user })
  }, [])

  const logout = useCallback(async () => {
    await api.post<void>(LOGOUT_PATH)
    setState({ status: 'anonymous' })
  }, [])

  const value = useMemo<SessionValue>(
    () => ({
      status: state.status,
      user: state.status === 'authenticated' ? state.user : null,
      login,
      logout,
    }),
    [state, login, logout],
  )

  if (state.status === 'loading') {
    return (
      <div className="session-loading" role="status">
        <span className="session-loading__brand">
          <Logo className="app-brand__mark" />
          Timesheet
        </span>
        <span className="session-loading__bar" aria-hidden="true">
          <span />
        </span>
        <span className="visually-hidden">Loading your session…</span>
      </div>
    )
  }

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
}
