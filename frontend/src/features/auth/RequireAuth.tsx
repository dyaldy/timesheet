import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useSession } from './session'

/**
 * Wraps the routes that need a signed-in user.
 *
 * An anonymous visitor is sent to the login page with the attempted location
 * in router state, so a later phase can return them there after signing in.
 * This is convenience only: the backend re-checks every request, so hiding a
 * route is never what protects the data.
 */
export default function RequireAuth({ children }: { children: ReactNode }) {
  const { status } = useSession()
  const location = useLocation()

  if (status === 'anonymous') {
    return <Navigate to="/login" state={{ from: location }} replace />
  }

  return <>{children}</>
}
