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

const HERO_IMAGE =
  'https://coresg-normal.trae.ai/api/ide/v1/text_to_image?prompt=' +
  encodeURIComponent(
    'A flat vector illustration of a modern time-tracking dashboard: weekly ' +
      'hours summary cards, a bar chart of logged minutes, a small calendar ' +
      'grid, violet and purple accent palette, soft light background, generous ' +
      'whitespace, minimal, no text, no words',
  ) +
  '&image_size=landscape_16_9'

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
          {/* Decorative product illustration: the headline and copy already
              carry the meaning, so it is hidden from assistive technology. */}
          <img
            className="landing-hero-image"
            src={HERO_IMAGE}
            alt=""
            width="640"
            height="360"
            loading="eager"
          />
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
