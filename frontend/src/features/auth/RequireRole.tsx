import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import type { Role } from '../../api/types'
import { useSession } from './session'

/**
 * Wraps routes only one role may see, e.g. an ADMIN-only screen.
 *
 * A wrong-role visitor lands on the "access denied" surface. As with
 * `RequireAuth`, this only shapes the UI — the API refuses the request on its
 * own, so the role check that matters is on the server.
 */
export default function RequireRole({ role, children }: { role: Role; children: ReactNode }) {
  const { user } = useSession()

  if (user === null || user.role !== role) {
    return <Navigate to="/denied" replace />
  }

  return <>{children}</>
}
