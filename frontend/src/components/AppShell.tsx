import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useSession } from '../features/auth/session'
import Avatar from './Avatar'
import Logo from './Logo'

/** The signed-in navigation. The Users entry is appended for an Admin only. */
const NAV_LINKS = [
  { to: '/dashboard', label: 'Dashboard' },
  { to: '/timesheets', label: 'Timesheets' },
  { to: '/reports', label: 'Reports' },
]

/**
 * True while the viewport is narrow enough for CSS to collapse the nav into a
 * drawer.
 *
 * The collapsed drawer is hidden with `max-height`, which hides it visually but
 * leaves it reachable by Tab and readable by a screen reader — so the nav is
 * also marked `inert` while it is closed. That must only happen at drawer
 * widths: the same element is the ordinary horizontal nav on a wide screen.
 */
function useDrawerNav(): boolean {
  const [drawer, setDrawer] = useState(() => window.matchMedia('(max-width: 900px)').matches)

  useEffect(() => {
    const query = window.matchMedia('(max-width: 900px)')
    const onChange = (event: MediaQueryListEvent) => setDrawer(event.matches)
    query.addEventListener('change', onChange)
    return () => query.removeEventListener('change', onChange)
  }, [])

  return drawer
}

/** The drawer's hamburger, which becomes a cross while it is open. */
function MenuIcon({ open }: { open: boolean }) {
  return (
    <svg width="16" height="16" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">
      {open ? (
        <path
          d="M3.5 3.5l9 9m0-9l-9 9"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
        />
      ) : (
        <path
          d="M2.5 4.5h11M2.5 8h11M2.5 11.5h11"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
        />
      )}
    </svg>
  )
}

/** The frame every signed-in page renders inside: header, nav, user, content. */
export default function AppShell() {
  const { user, logout } = useSession()
  const navigate = useNavigate()
  const [navOpen, setNavOpen] = useState(false)
  const drawer = useDrawerNav()

  function closeNav() {
    setNavOpen(false)
  }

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
      {/* First focusable element on the page, so a keyboard user can jump the
          header. It only becomes visible once it has focus. */}
      <a className="skip-link" href="#main">
        Skip to content
      </a>

      <header className="app-header">
        <div className="app-header__inner">
          <Link className="app-brand" to="/dashboard" onClick={closeNav}>
            <Logo className="app-brand__mark" />
            Timesheet
          </Link>

          <button
            type="button"
            className="app-nav__toggle"
            aria-expanded={navOpen}
            aria-controls="app-nav"
            onClick={() => setNavOpen((open) => !open)}
          >
            <MenuIcon open={navOpen} />
            {navOpen ? 'Close' : 'Menu'}
          </button>

          <nav
            id="app-nav"
            className={`app-nav${navOpen ? ' is-open' : ''}`}
            aria-label="Main"
            inert={drawer && !navOpen}
          >
            {NAV_LINKS.map((link) => (
              <NavLink key={link.to} className="app-nav__link" to={link.to} onClick={closeNav}>
                {link.label}
              </NavLink>
            ))}
            {/* User management is admin-only, so the link is hidden from a User.
                `RequireRole` on the route enforces the same rule in the UI. */}
            {user?.role === 'ADMIN' && (
              <NavLink className="app-nav__link" to="/users" onClick={closeNav}>
                Users
              </NavLink>
            )}
          </nav>

          <div className="app-user">
            {user !== null && (
              <>
                <Avatar name={user.name} />
                <span className="app-user__meta">
                  <span className="app-user__name">{user.name}</span>
                  <span className="app-user__role">{user.role}</span>
                </span>
              </>
            )}
            <button
              className="btn btn--ghost btn--sm"
              type="button"
              onClick={() => void handleLogout()}
            >
              Log out
            </button>
          </div>
        </div>
      </header>

      <main className="app-main" id="main" tabIndex={-1}>
        <Outlet />
      </main>

      <footer className="app-footer">Timesheet — a small ledger for working hours.</footer>
    </div>
  )
}
