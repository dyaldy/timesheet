import { useEffect, useState } from 'react'
import { ApiError, api, apiBaseUrl } from './api/client'
import './App.css'

const HEALTH_PATH = '/actuator/health'

type HealthState =
  | { status: 'loading' }
  | { status: 'up'; detail: string }
  | { status: 'error'; message: string }

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    // status 0 means no request was made — the client explains why.
    return error.status === 0 ? error.message : `HTTP ${error.status} — ${error.message}`
  }
  return `Unreachable — ${error instanceof Error ? error.message : 'unknown error'}`
}

function App() {
  const [health, setHealth] = useState<HealthState>({ status: 'loading' })

  useEffect(() => {
    let cancelled = false

    async function checkHealth() {
      try {
        const body: unknown = await api.get(HEALTH_PATH)
        if (!cancelled) {
          setHealth({ status: 'up', detail: JSON.stringify(body) })
        }
      } catch (error) {
        if (cancelled) {
          return
        }
        setHealth({ status: 'error', message: describeError(error) })
      }
    }

    void checkHealth()
    return () => {
      cancelled = true
    }
  }, [])

  return (
    <main>
      <h1>Timesheet</h1>
      <p>Backend health ({apiBaseUrl === undefined ? HEALTH_PATH : `${apiBaseUrl}${HEALTH_PATH}`})</p>
      {health.status === 'loading' && <p>Checking…</p>}
      {health.status === 'up' && <p>UP — {health.detail}</p>}
      {health.status === 'error' && <p>{health.message}</p>}
    </main>
  )
}

export default App
