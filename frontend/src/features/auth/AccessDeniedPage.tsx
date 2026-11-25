import { Link } from 'react-router-dom'
import EmptyState from '../../components/EmptyState'

/** The 403 surface: what a signed-in user sees when a page is not for their role. */
export default function AccessDeniedPage() {
  return (
    <section className="page page--centered">
      <EmptyState
        title="Access denied"
        variant="muted"
        action={
          <Link className="btn" to="/">
            Back to home
          </Link>
        }
      >
        Your account does not have permission to view that page.
      </EmptyState>
    </section>
  )
}
