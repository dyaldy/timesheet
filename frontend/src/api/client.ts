/**
 * The single HTTP client every feature talks to the backend through.
 *
 * Three things are decided here once so no feature has to repeat them:
 *
 * - the base URL comes from `VITE_API_BASE_URL` (see `frontend/.env.example`);
 * - `credentials: 'include'` is always set, so the session cookie is sent with
 *   every request. Browser calls are cross-origin in development, so the
 *   backend answers with `Access-Control-Allow-Credentials: true` for the
 *   origins listed in `APP_CORS_ALLOWED_ORIGINS`.
 * - CSRF: the backend enables Spring Security's SPA CSRF handling
 *   (`csrf.spa()`), which writes a readable `XSRF-TOKEN` cookie. Any request
 *   that is not a safe method must echo that value back in the `X-XSRF-TOKEN`
 *   header, or the backend answers 403. Doing it here means no feature has to.
 *
 * A failed response becomes an {@link ApiError} carrying the HTTP status, so
 * callers can branch on 400 / 401 / 403 / 404 / 409 / 503 without re-parsing
 * the body themselves. The error body is `{"message": "..."}`.
 */

const MISSING_CONFIG =
  'VITE_API_BASE_URL is not set — copy frontend/.env.example to frontend/.env'

/** Base URL of the backend API, or `undefined` when the env var is not set. */
export const apiBaseUrl: string | undefined = import.meta.env.VITE_API_BASE_URL

/**
 * An error response from the API.
 *
 * `status` is the HTTP status code, or `0` when no request was made at all
 * (the base URL is not configured). `body` is the parsed error payload when
 * the response had one — the backend's shape is `{"message": "..."}`.
 */
export class ApiError extends Error {
  readonly status: number
  readonly body: unknown

  constructor(status: number, message: string, body?: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.body = body
  }
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'

/**
 * The value of a first-party cookie, or `undefined` when it is absent.
 *
 * Cookies ignore the port, so in development the `XSRF-TOKEN` cookie the
 * backend (:8080) sets is readable by the SPA (:5173) — both are `localhost`.
 */
function readCookie(name: string): string | undefined {
  const prefix = `${name}=`
  for (const cookie of document.cookie.split(';')) {
    const entry = cookie.trim()
    if (entry.startsWith(prefix)) {
      return decodeURIComponent(entry.slice(prefix.length))
    }
  }
  return undefined
}

function parseBody(text: string): unknown {
  if (text === '') {
    return undefined
  }
  try {
    return JSON.parse(text)
  } catch {
    // Not JSON (an HTML error page, for instance). Keep the text so the status
    // stays the primary signal instead of a SyntaxError masking it.
    return text
  }
}

function messageFrom(body: unknown, status: number): string {
  if (typeof body === 'object' && body !== null && 'message' in body) {
    const { message } = body
    if (typeof message === 'string' && message !== '') {
      return message
    }
  }
  return `HTTP ${status}`
}

async function request<T>(
  method: Method,
  path: string,
  body?: unknown,
): Promise<T> {
  if (apiBaseUrl === undefined) {
    throw new ApiError(0, MISSING_CONFIG)
  }

  const headers: Record<string, string> = {}
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (method !== 'GET') {
    const csrfToken = readCookie(CSRF_COOKIE)
    if (csrfToken !== undefined) {
      headers[CSRF_HEADER] = csrfToken
    }
  }

  const response = await fetch(`${apiBaseUrl}${path}`, {
    method,
    credentials: 'include',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })

  const payload = parseBody(await response.text())

  if (!response.ok) {
    throw new ApiError(response.status, messageFrom(payload, response.status), payload)
  }

  // 204 (delete, logout) and any empty 200 carry no body.
  return payload as T
}

export const api = {
  get: <T>(path: string): Promise<T> => request<T>('GET', path),
  post: <T>(path: string, body?: unknown): Promise<T> => request<T>('POST', path, body),
  put: <T>(path: string, body?: unknown): Promise<T> => request<T>('PUT', path, body),
  patch: <T>(path: string, body?: unknown): Promise<T> => request<T>('PATCH', path, body),
  delete: (path: string): Promise<void> => request<void>('DELETE', path),
}
