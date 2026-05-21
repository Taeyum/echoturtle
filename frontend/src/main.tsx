import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/styles/globals.css'
import App from './App'

async function enableMocking() {
  const shouldMock = import.meta.env.DEV && import.meta.env.VITE_ENABLE_MSW === 'true'

  if (shouldMock) {
    const { worker } = await import('@/mocks/browser')
    return worker.start({ onUnhandledRequest: 'bypass' })
  }
}

function registerServiceWorker() {
  if (!('serviceWorker' in navigator)) return

  window.addEventListener('load', () => {
    if (import.meta.env.DEV) {
      navigator.serviceWorker.getRegistrations().then((registrations) => {
        registrations.forEach((registration) => {
          const scriptUrl = registration.active?.scriptURL ?? registration.installing?.scriptURL ?? registration.waiting?.scriptURL
          if (scriptUrl?.endsWith('/sw.js')) {
            registration.unregister()
          }
        })
      })
      return
    }

    navigator.serviceWorker.register('/sw.js').catch(() => {
      // Push/PWA service worker registration is optional.
    })
  })
}

registerServiceWorker()

enableMocking()
  .catch((error) => {
    console.warn('[MSW] Mock Service Worker startup failed. Continuing without API mocks.', error)
  })
  .finally(() => {
    createRoot(document.getElementById('root')!).render(
      <StrictMode>
        <App />
      </StrictMode>,
    )
  })
