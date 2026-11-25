import { Link, Navigate } from 'react-router-dom'
import Logo from '../../components/Logo'
import { useSession } from '../auth/session'

/**
 * The public landing page at `/`.
 *
 * It is the only screen an anonymous visitor sees, so it carries its own
 * minimal frame (brand + sign-in) rather than the signed-in `AppShell`.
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
      <header className="landing__header">
        <div className="landing__header-inner">
          <span className="app-brand">
            <Logo className="app-brand__mark" />
            Timesheet
          </span>
          <Link className="btn btn--primary btn--sm" to="/login">
            Sign in
          </Link>
        </div>
      </header>

      <main className="landing__main">
        <section className="hero" aria-labelledby="landing-hero-heading">
          <div>
            <p className="hero__eyebrow">A small ledger for working hours</p>
            <h1 className="hero__title" id="landing-hero-heading">
              Track your work, see where the time goes.
            </h1>
            <p className="hero__lede">
              Record each activity in minutes, review your totals per project and period, and let
              administrators keep every account in order — all from one place.
            </p>
            <div className="hero__actions">
              <Link className="btn btn--primary" to="/login">
                Sign in to get started
              </Link>
              <a className="btn btn--ghost" href="#features">
                What you can do
              </a>
            </div>
            <p className="hero__note">Accounts are created by an administrator — there is no self sign-up.</p>
          </div>

          {/* Decorative product illustration, drawn rather than photographed so
              it costs no request and follows the theme tokens. The headline
              and copy already carry the meaning, so it is hidden from
              assistive technology. */}
          <div className="hero__art" aria-hidden="true">
            <svg viewBox="0 0 560 380" xmlns="http://www.w3.org/2000/svg" focusable="false">
              {/* The desk: a warmer, slightly sunken tone, so the sheet below
                  reads as paper laid on top of it. */}
              <rect width="560" height="380" rx="20" fill="var(--surface-2)" />

              {/* The sheet is tilted a touch — a page someone actually filled
                  in, not an interface mock-up. */}
              <g transform="rotate(-1.4 280 190)">
                <rect x="60" y="38" width="360" height="312" rx="10" fill="var(--line)" opacity="0.45" />
                <rect
                  x="56"
                  y="34"
                  width="360"
                  height="312"
                  rx="10"
                  fill="var(--surface)"
                  stroke="var(--line-2)"
                />

                {/* Bound, not loose: three punched holes down the left edge. */}
                <circle cx="72" cy="110" r="6" fill="var(--surface-2)" stroke="var(--line-2)" />
                <circle cx="72" cy="190" r="6" fill="var(--surface-2)" stroke="var(--line-2)" />
                <circle cx="72" cy="270" r="6" fill="var(--surface-2)" stroke="var(--line-2)" />

                {/* The ruled margin — the one red line every ledger has. */}
                <line x1="92" y1="34" x2="92" y2="346" stroke="var(--accent)" strokeOpacity="0.35" />

                {/* Two written lines at the head of the page. */}
                <rect x="104" y="54" width="150" height="11" rx="5" fill="var(--ink)" opacity="0.75" />
                <rect x="104" y="74" width="88" height="8" rx="4" fill="var(--ink-3)" />

                {/* Ruled lines, dotted like the page rules in the app itself. */}
                <g stroke="var(--line)" strokeDasharray="2 5">
                  <line x1="104" y1="110" x2="396" y2="110" />
                  <line x1="104" y1="144" x2="396" y2="144" />
                  <line x1="104" y1="178" x2="396" y2="178" />
                  <line x1="104" y1="212" x2="396" y2="212" />
                </g>

                {/* Four entries: what was done, and how long it took. */}
                <DetailRow line={110} width={124} duration="1:30" />
                <DetailRow line={144} width={96} duration="0:45" />
                <DetailRow line={178} width={142} duration="2:15" />
                <DetailRow line={212} width={108} duration="1:00" />

                {/* The day's total, ruled off and stamped in the accent. */}
                <line x1="104" y1="246" x2="396" y2="246" stroke="var(--line-2)" />
                <rect x="316" y="228" width="80" height="20" rx="6" fill="var(--accent)" />
                <text
                  x="356"
                  y="242"
                  textAnchor="middle"
                  fill="var(--paper)"
                  style={{ fontFamily: 'var(--font-mono)', fontSize: '12px', fontWeight: 700 }}
                >
                  6:30
                </text>

                {/* The stamp, angled and overlapping the page edge so it reads
                    as applied rather than drawn. Same mark as the logo. */}
                <g transform="rotate(-9 386 300)">
                  <rect
                    x="330"
                    y="272"
                    width="112"
                    height="56"
                    rx="9"
                    fill="none"
                    stroke="var(--accent)"
                    strokeWidth="2.5"
                    opacity="0.85"
                  />
                  <rect
                    x="337"
                    y="279"
                    width="98"
                    height="42"
                    rx="6"
                    fill="none"
                    stroke="var(--accent)"
                    opacity="0.45"
                  />
                  <text
                    x="386"
                    y="305"
                    textAnchor="middle"
                    fill="var(--accent)"
                    style={{
                      fontFamily: 'var(--font-mono)',
                      fontSize: '12px',
                      fontWeight: 700,
                      letterSpacing: '2px',
                    }}
                  >
                    LOGGED
                  </text>
                </g>
              </g>
            </svg>
          </div>
        </section>

        <section id="features" aria-labelledby="landing-features-heading">
          <div className="features__head">
            <h2 id="landing-features-heading">What you can do</h2>
            <p className="eyebrow">Three habits</p>
          </div>
          <ul className="feature-grid">
            <li className="feature-card">
              <span className="feature-card__icon">
                <FeatureIcon kind="record" />
              </span>
              <h3 className="feature-card__title">Record your time</h3>
              <p className="feature-card__body">
                Add an entry per activity with a date, project, duration in minutes and an optional
                note.
              </p>
            </li>
            <li className="feature-card">
              <span className="feature-card__icon">
                <FeatureIcon kind="totals" />
              </span>
              <h3 className="feature-card__title">See your totals</h3>
              <p className="feature-card__body">
                Review how your minutes add up per project and date range, in both minutes and hours
                and minutes.
              </p>
            </li>
            <li className="feature-card">
              <span className="feature-card__icon">
                <FeatureIcon kind="admin" />
              </span>
              <h3 className="feature-card__title">Admins keep it tidy</h3>
              <p className="feature-card__body">
                Administrators manage accounts and read reports across users, while everyone keeps
                their own entries private.
              </p>
            </li>
          </ul>
        </section>
      </main>

      <footer className="landing__footer">
        <div className="landing__footer-inner">
          <span>Timesheet — a small ledger for working hours.</span>
          <span>React · Spring Boot · PostgreSQL</span>
        </div>
      </footer>
    </div>
  )
}

/**
 * One written line of the illustration: the activity as a stroke of ink, the
 * duration as a figure at the right margin.
 *
 * It exists so the twelve repeated numbers of the page are described once —
 * the SVG above stays readable as a picture of a page.
 */
function DetailRow({ line, width, duration }: { line: number; width: number; duration: string }) {
  return (
    <g>
      <rect x="104" y={line - 14} width={width} height={9} rx="4" fill="var(--ink)" opacity="0.5" />
      <rect x="332" y={line - 18} width="62" height="18" rx="6" fill="var(--accent-tint)" />
      <text
        x="363"
        y={line - 5}
        textAnchor="middle"
        fill="var(--accent-2)"
        style={{ fontFamily: 'var(--font-mono)', fontSize: '11px', fontWeight: 600 }}
      >
        {duration}
      </text>
    </g>
  )
}

/** The three feature glyphs, drawn on a shared 20×20 grid so they sit level. */
function FeatureIcon({ kind }: { kind: 'record' | 'totals' | 'admin' }) {
  return (
    <svg viewBox="0 0 20 20" width="20" height="20" fill="none" aria-hidden="true" focusable="false">
      {kind === 'record' && (
        <>
          <rect
            x="2.6"
            y="2.6"
            width="14.8"
            height="14.8"
            rx="4"
            stroke="currentColor"
            strokeWidth="1.6"
          />
          <path
            d="M10 6.6v6.8M6.6 10h6.8"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </>
      )}
      {kind === 'totals' && (
        <path
          d="M4.5 16.5v-5.5M10 16.5v-11M15.5 16.5v-7.5"
          stroke="currentColor"
          strokeWidth="2.2"
          strokeLinecap="round"
        />
      )}
      {kind === 'admin' && (
        <path
          d="M10 2.6l5.6 2.2v4.7c0 3.3-2.3 5.8-5.6 7-3.3-1.2-5.6-3.7-5.6-7V4.8z"
          stroke="currentColor"
          strokeWidth="1.6"
          strokeLinejoin="round"
        />
      )}
    </svg>
  )
}
