import { createBrowserRouter, Navigate } from 'react-router-dom'
import AppShell from './components/AppShell'
import HomePage from './HomePage'
import AccessDeniedPage from './features/auth/AccessDeniedPage'
import LoginPage from './features/auth/LoginPage'
import RequireAuth from './features/auth/RequireAuth'
import RequireRole from './features/auth/RequireRole'
import ReportPage from './features/reports/ReportPage'
import TimesheetDetailPage from './features/timesheets/TimesheetDetailPage'
import TimesheetListPage from './features/timesheets/TimesheetListPage'
import UserListPage from './features/users/UserListPage'

/**
 * The app's route table.
 *
 * `/login` is public; everything else lives inside the shell and is behind
 * `RequireAuth`, so an anonymous visitor is redirected before any protected
 * screen mounts. `/users` additionally sits behind `RequireRole`, so it is
 * hidden from a User. Unknown paths fall back to the home route.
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
      { path: 'timesheets', element: <TimesheetListPage /> },
      // One entry's detail / edit / delete screen (FR-TIME-02/03/04).
      { path: 'timesheets/:id', element: <TimesheetDetailPage /> },
      // The report is for every signed-in role: a User sees their own totals,
      // an Admin may also filter by user (FR-REPORT-01/02).
      { path: 'reports', element: <ReportPage /> },
      {
        path: 'users',
        element: (
          <RequireRole role="ADMIN">
            <UserListPage />
          </RequireRole>
        ),
      },
      { path: 'denied', element: <AccessDeniedPage /> },
    ],
  },
  { path: '*', element: <Navigate to="/" replace /> },
])
