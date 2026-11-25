import type { ReactNode } from 'react'

interface EmptyStateProps {
  /** Short headline. */
  title: string
  /** Supporting sentence — for a failure, the server's own wording. */
  children?: ReactNode
  /** A control that gives the reader somewhere to go. */
  action?: ReactNode
  /**
   * `muted` for "there is nothing here"; the default accent tint is for
   * "something went wrong", where the state wants to be noticed.
   */
  variant?: 'accent' | 'muted'
}

/**
 * The single surface every empty, error and not-found branch renders, so those
 * moments are designed once instead of being a bare sentence on each page.
 *
 * `role="status"` makes the state announced when it replaces a loading
 * skeleton; a hard failure is announced by the `.notice--error` block instead.
 */
export default function EmptyState({
  title,
  children,
  action,
  variant = 'accent',
}: EmptyStateProps) {
  return (
    <div className="state" role="status">
      <div
        className={`state__art${variant === 'muted' ? ' state__art--muted' : ''}`}
        aria-hidden="true"
      >
        {/* A blank ruled sheet: the ledger with nothing written on it yet. */}
        <svg viewBox="0 0 104 80" width="104" height="80" fill="none" focusable="false">
          <rect
            x="12"
            y="6"
            width="80"
            height="68"
            rx="8"
            fill="var(--surface-2)"
            stroke="var(--line-2)"
            strokeWidth="1.5"
          />
          <path
            d="M28 26h48M28 37h48M28 48h30"
            stroke="var(--line-2)"
            strokeWidth="1.8"
            strokeLinecap="round"
          />
          {/* `currentColor` is the accent (or muted ink) the wrapper sets. */}
          <path
            d="M28 62h22"
            stroke="currentColor"
            strokeWidth="2.4"
            strokeLinecap="round"
          />
        </svg>
      </div>
      <p className="state__title">{title}</p>
      {children !== undefined && <p className="state__body">{children}</p>}
      {action !== undefined && <div className="state__action">{action}</div>}
    </div>
  )
}
