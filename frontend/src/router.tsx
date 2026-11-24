import { createBrowserRouter, Navigate } from 'react-router-dom'
import AppShell from './components/AppShell'
import AccessDeniedPage from './features/auth/AccessDeniedPage'
import LoginPage from './features/auth/LoginPage'
import RequireAuth from './features/auth/RequireAuth'
import RequireRole from './features/auth/RequireRole'
import DashboardPage from './features/home/DashboardPage'
import LandingPage from './features/landing/LandingPage'
import ReportPage from './features/reports/ReportPage'
import TimesheetDetailPage from './features/timesheets/TimesheetDetailPage'
import TimesheetListPage from './features/timesheets/TimesheetListPage'
import UserListPage from './features/users/UserListPage'

/**
 * The app's route table.
 *
 * `/` (the landing page) and `/login` are public. Every other route lives inside
 * the shell and is behind `RequireAuth`, so an anonymous visitor is redirected
 * before any protected screen mounts. `/users` additionally sits behind
 * `RequireRole`, so it is hidden from a User. Unknown paths fall back to `/`,
 * which either shows the landing page or, for a signed-in visitor, sends them on
 * to their dashboard.
 */
export const router = createBrowserRouter([
  { path: '/', element: <LandingPage /> },
  { path: '/login', element: <LoginPage /> },
  {
    element: (
      <RequireAuth>
        <AppShell />
      </RequireAuth>
    ),
    children: [
      { path: 'dashboard', element: <DashboardPage /> },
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
