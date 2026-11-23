import { createBrowserRouter, Navigate } from 'react-router-dom'
import AppShell from './components/AppShell'
import HomePage from './HomePage'
import AccessDeniedPage from './features/auth/AccessDeniedPage'
import LoginPage from './features/auth/LoginPage'
import RequireAuth from './features/auth/RequireAuth'

/**
 * The app's route table.
 *
 * `/login` is public; everything else lives inside the shell and is behind
 * `RequireAuth`, so an anonymous visitor is redirected before any protected
 * screen mounts. Unknown paths fall back to the home route.
 */
export const router = createBrowserRouter([
  { path: '/login', element: <LoginPage /> },
  {
    element: (
      <RequireAuth>
        <AppShell />
      </RequireAuth>
    ),
    children: [
      { index: true, element: <HomePage /> },
      { path: 'denied', element: <AccessDeniedPage /> },
    ],
  },
  { path: '*', element: <Navigate to="/" replace /> },
])
