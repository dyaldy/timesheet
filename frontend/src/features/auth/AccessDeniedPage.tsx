import { Link } from 'react-router-dom'

/** The 403 surface: what a signed-in user sees when a page is not for their role. */
export default function AccessDeniedPage() {
  return (
    <section className="access-denied">
      <h2>Access denied</h2>
      <p>Your account does not have permission to view that page.</p>
      <Link to="/">Back to home</Link>
    </section>
  )
}
