import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/styles/globals.css'
import { FEATURES } from '@/config/features'
import App from './App'

async function enableMocking() {
  const shouldMock = import.meta.env.DEV && (FEATURES.pushSubscriptionApi || FEATURES.notifications)

  if (shouldMock) {
    const { worker } = await import('@/mocks/browser')
    return worker.start({ onUnhandledRequest: 'bypass' })
  }
}

function registerServiceWorker() {
  if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('/sw.js').catch(() => {
        // Service Worker 등록 실패 시 조용히 무시 (앱 기능에 영향 없음)
      })
    })
  }
}

registerServiceWorker()

enableMocking().then(() => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
})
