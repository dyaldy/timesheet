import { useEffect, useState } from 'react'
import './App.css'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL

type HealthState =
  | { status: 'loading' }
  | { status: 'up'; detail: string }
  | { status: 'error'; message: string }

const MISSING_CONFIG =
  'VITE_API_BASE_URL is not set — copy frontend/.env.example to frontend/.env'

function App() {
  const [health, setHealth] = useState<HealthState>(() =>
    API_BASE_URL === undefined
      ? { status: 'error', message: MISSING_CONFIG }
      : { status: 'loading' },
  )

  useEffect(() => {
    if (API_BASE_URL === undefined) {
      return
    }

    const controller = new AbortController()

    async function checkHealth(baseUrl: string) {
      try {
        const response = await fetch(`${baseUrl}/actuator/health`, {
          signal: controller.signal,
        })
        if (!response.ok) {
          setHealth({ status: 'error', message: `HTTP ${response.status}` })
          return
        }
        const body: unknown = await response.json()
        setHealth({ status: 'up', detail: JSON.stringify(body) })
      } catch (error) {
        if (controller.signal.aborted) {
          return
        }
        setHealth({
          status: 'error',
          message: error instanceof Error ? error.message : 'unknown error',
        })
      }
    }

    void checkHealth(API_BASE_URL)
    return () => controller.abort()
  }, [])

  return (
    <main>
      <h1>Timesheet</h1>
      <p>Backend health ({API_BASE_URL}/actuator/health)</p>
      {health.status === 'loading' && <p>Checking…</p>}
      {health.status === 'up' && <p>UP — {health.detail}</p>}
      {health.status === 'error' && <p>Unreachable — {health.message}</p>}
    </main>
  )
}

export default App
