import { useSession } from './features/auth/session'

/** The landing page behind the login: proves the session round-trip works. */
export default function HomePage() {
  const { user } = useSession()

  return (
    <section>
      <h2>Signed in</h2>
      {user !== null && (
        <p>
          You are signed in as <strong>{user.name}</strong> ({user.email}), role {user.role}.
        </p>
      )}
      <p>Report screens arrive in a later phase.</p>
    </section>
  )
}
