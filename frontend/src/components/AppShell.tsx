import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useSession } from '../features/auth/session'

/** The frame every signed-in page renders inside: header, user, logout, content. */
export default function AppShell() {
  const { user, logout } = useSession()
  const navigate = useNavigate()

  async function handleLogout() {
    try {
      await logout()
    } catch {
      // Even if the server call fails the local session is gone from the user's
      // point of view; the route guard sends them to the login page either way.
    }
    navigate('/login', { replace: true })
  }

  return (
    <div className="app-shell">
      <header className="app-header">
        <Link className="app-brand" to="/dashboard">
          Timesheet
        </Link>
        <nav className="app-nav">
          <NavLink to="/dashboard">Dashboard</NavLink>
          {/* Timesheets are the signed-in user's own entries, so this link is
              shown to every role. */}
          <NavLink to="/timesheets">Timesheets</NavLink>
          {/* The report is for every role too: a User sees their own totals, an
              Admin may also filter by user. */}
          <NavLink to="/reports">Reports</NavLink>
          {/* User management is admin-only, so the link is hidden from a User.
              `RequireRole` on the route enforces the same rule in the UI. */}
          {user?.role === 'ADMIN' && <NavLink to="/users">Users</NavLink>}
        </nav>
        <div className="app-user">
          {user !== null && (
            <span className="app-user-name">
              {user.name} · {user.role}
            </span>
          )}
          <button type="button" onClick={() => void handleLogout()}>
            Log out
          </button>
        </div>
      </header>

      <main className="app-main">
        <Outlet />
      </main>
    </div>
  )
}
