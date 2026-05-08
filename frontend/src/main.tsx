import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/styles/globals.css'
import { FEATURES } from '@/config/features'
import App from './App'

async function enableMocking() {
  const shouldMock = import.meta.env.DEV && import.meta.env.VITE_ENABLE_MSW === 'true'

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

enableMocking().catch((error) => {
  console.warn('[MSW] Mock Service Worker startup failed. Continuing without API mocks.', error)
}).finally(() => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
})
