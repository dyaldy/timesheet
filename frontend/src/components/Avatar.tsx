/**
 * A person's initials on a warm disc, used by the shell and the admin list.
 *
 * Decorative: the name is always rendered as text beside it, so the mark is
 * hidden from assistive technology rather than read out as a duplicate.
 */
export default function Avatar({ name }: { name: string }) {
  return (
    <span className="avatar" aria-hidden="true">
      {initials(name)}
    </span>
  )
}

/** First and last initial, so "Dana Okonkwo" reads `DO` and "Dana" reads `D`. */
function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter((part) => part !== '')
  if (parts.length === 0) {
    return '?'
  }
  const first = parts[0].charAt(0)
  const last = parts.length > 1 ? parts[parts.length - 1].charAt(0) : ''
  return `${first}${last}`.toUpperCase()
}
