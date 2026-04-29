import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/styles/globals.css'
import App from './App'

async function enableMocking() {
  const shouldMock =
    import.meta.env.DEV &&
    (import.meta.env.VITE_ENABLE_PUSH === 'true' || import.meta.env.VITE_ENABLE_NOTIFICATIONS === 'true')

  if (shouldMock) {
    const { worker } = await import('@/mocks/browser')
    return worker.start({ onUnhandledRequest: 'bypass' })
  }
}

enableMocking().then(() => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
})
