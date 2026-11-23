import { createContext, useContext } from 'react'
import type { MeResponse } from '../../api/types'

/**
 * The session the SPA is running under.
 *
 * `status` is `loading` only while the initial `GET /api/me` is in flight;
 * `SessionProvider` does not render its children until that settles, so a
 * consumer never observes `loading`.
 */
export interface SessionValue {
  status: 'loading' | 'authenticated' | 'anonymous'
  /** The signed-in user, or `null` when anonymous. */
  user: MeResponse | null
  /** Signs in; rejects with an `ApiError` (401) when the credentials fail. */
  login: (email: string, password: string) => Promise<void>
  /** Ends the server-side session and drops the local user. */
  logout: () => Promise<void>
}

export const SessionContext = createContext<SessionValue | null>(null)

/** Reads the current session. Throws outside a `SessionProvider`. */
export function useSession(): SessionValue {
  const value = useContext(SessionContext)
  if (value === null) {
    throw new Error('useSession must be used inside a <SessionProvider>')
  }
  return value
}
