import { Link, Navigate } from 'react-router-dom'
import { useSession } from '../auth/session'

/**
 * The public landing page at `/`.
 *
 * It is the only screen an anonymous visitor sees, so it carries its own
 * minimal frame (brand + sign-in link) rather than the signed-in `AppShell`.
 * A visitor who is already signed in has no use for it and is sent straight to
 * their dashboard, which keeps `/` as the natural "where am I" entry point.
 */

export default function LandingPage() {
  const { status } = useSession()

  if (status === 'authenticated') {
    return <Navigate to="/dashboard" replace />
  }

  return (
    <div className="landing">
      <header className="landing-header">
        <span className="landing-brand">Timesheet</span>
        <Link className="landing-signin" to="/login">
          Sign in
        </Link>
      </header>

      <main className="landing-main">
        <section className="landing-hero" aria-labelledby="landing-hero-heading">
          <div className="landing-hero-copy">
            <h1 id="landing-hero-heading">Track your work, see where the time goes.</h1>
            <p>
              Record each activity in minutes, review your totals per project and
              period, and let administrators keep every account in order — all from
              one place.
            </p>
            <Link className="landing-cta" to="/login">
              Sign in to get started
            </Link>
          </div>
          {/* Decorative product illustration. The headline and copy already
              carry the meaning, so it is marked non-interactive and hidden from
              assistive technology. */}
          <div className="landing-hero-image" aria-hidden="true">
            <svg
              viewBox="0 0 640 360"
              role="img"
              preserveAspectRatio="xMidYMid meet"
              xmlns="http://www.w3.org/2000/svg"
            >
              {/* Card background */}
              <rect x="20" y="20" width="600" height="320" rx="14" fill="var(--bg)" stroke="var(--border)" />

              {/* Metric cards row */}
              <g>
                <rect x="44" y="48" width="168" height="84" rx="8" fill="var(--social-bg)" stroke="var(--border)" />
                <rect x="220" y="48" width="168" height="84" rx="8" fill="var(--social-bg)" stroke="var(--border)" />
                <rect x="396" y="48" width="200" height="84" rx="8" fill="var(--social-bg)" stroke="var(--border)" />
                <rect x="60" y="66" width="40" height="8" rx="4" fill="var(--text)" />
                <rect x="60" y="86" width="80" height="18" rx="4" fill="var(--accent)" />
                <rect x="236" y="66" width="40" height="8" rx="4" fill="var(--text)" />
                <rect x="236" y="86" width="60" height="18" rx="4" fill="var(--text-h)" />
                <rect x="412" y="66" width="56" height="8" rx="4" fill="var(--text)" />
                <rect x="412" y="86" width="100" height="18" rx="4" fill="var(--text-h)" />
              </g>

              {/* Chart heading */}
              <rect x="44" y="156" width="120" height="10" rx="5" fill="var(--text-h)" />

              {/* Bar chart */}
              <g>
                {/* Baseline */}
                <line x1="44" y1="296" x2="596" y2="296" stroke="var(--border)" strokeWidth="2" />
                {/* Bars, two alternating tones to suggest project totals */}
                <rect x="60" y="250" width="34" height="46" rx="4" fill="var(--accent)" />
                <rect x="104" y="210" width="34" height="86" rx="4" fill="var(--accent)" opacity="0.4" />
                <rect x="148" y="226" width="34" height="70" rx="4" fill="var(--accent)" />
                <rect x="192" y="182" width="34" height="114" rx="4" fill="var(--accent)" opacity="0.4" />
                <rect x="236" y="238" width="34" height="58" rx="4" fill="var(--accent)" />
                <rect x="280" y="166" width="34" height="130" rx="4" fill="var(--accent)" opacity="0.4" />
                <rect x="324" y="202" width="34" height="94" rx="4" fill="var(--accent)" />
                <rect x="368" y="244" width="34" height="52" rx="4" fill="var(--accent)" opacity="0.4" />
                <rect x="412" y="194" width="34" height="102" rx="4" fill="var(--accent)" />
                <rect x="456" y="150" width="34" height="146" rx="4" fill="var(--accent)" opacity="0.4" />
                <rect x="500" y="218" width="34" height="78" rx="4" fill="var(--accent)" />
                <rect x="544" y="258" width="34" height="38" rx="4" fill="var(--accent)" opacity="0.4" />
              </g>
            </svg>
          </div>
        </section>

        <section className="landing-features" aria-labelledby="landing-features-heading">
          <h2 id="landing-features-heading">What you can do</h2>
          <ul className="landing-feature-grid">
            <li className="landing-feature">
              <h3>Record your time</h3>
              <p>
                Add an entry per activity with a date, project, duration in minutes
                and an optional note.
              </p>
            </li>
            <li className="landing-feature">
              <h3>See your totals</h3>
              <p>
                Review how your minutes add up per project and date range, in both
                minutes and hours and minutes.
              </p>
            </li>
            <li className="landing-feature">
              <h3>Admins keep it tidy</h3>
              <p>
                Administrators manage accounts and read reports across users, while
                everyone keeps their own entries private.
              </p>
            </li>
          </ul>
        </section>
      </main>

      <footer className="landing-footer">
        Mini project timesheet — React, Spring Boot and PostgreSQL.
      </footer>
    </div>
  )
}
