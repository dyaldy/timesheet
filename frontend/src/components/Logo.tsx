interface LogoProps {
  /** Sizing comes from the call site's class (`.app-brand__mark`, …). */
  className?: string
}

/**
 * The brand mark: a ruled ledger page with a terracotta stamp at its corner.
 *
 * Inline SVG rather than a file, so it carries the current theme's tokens with
 * it and costs no request — the same rule the hero art follows, and the reason
 * is recorded in `docs/decisions.md` (2026-11-24).
 */
export default function Logo({ className }: LogoProps) {
  return (
    <svg
      className={className}
      viewBox="0 0 32 32"
      width="32"
      height="32"
      fill="none"
      aria-hidden="true"
      focusable="false"
    >
      {/* The page: five rules to a sheet, warm paper inside a warm outline. */}
      <rect
        x="4.5"
        y="3"
        width="21"
        height="24"
        rx="3.5"
        fill="var(--surface-2)"
        stroke="var(--line-2)"
        strokeWidth="1.5"
      />
      <path
        d="M10 11h11M10 15.5h11M10 20h6"
        stroke="var(--ink-3)"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
      {/* The stamp, overlapping the page's edge so it reads as applied, not drawn. */}
      <rect x="18" y="18" width="10" height="10" rx="2.5" fill="var(--accent)" />
      <path
        d="M20.6 23.1l1.7 1.7 3.1-3.4"
        stroke="var(--paper)"
        strokeWidth="1.7"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  )
}
