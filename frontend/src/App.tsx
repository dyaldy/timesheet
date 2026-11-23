import { RouterProvider } from 'react-router-dom'
import { SessionProvider } from './features/auth/SessionProvider'
import { router } from './router'
import './App.css'

function App() {
  return (
    <SessionProvider>
      <RouterProvider router={router} />
    </SessionProvider>
  )
}

export default App
