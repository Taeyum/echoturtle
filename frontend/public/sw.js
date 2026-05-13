/* Service Worker for Web Push Notifications */

function normalizeNotificationUrl(rawUrl) {
  const url = new URL(rawUrl || '/', self.location.origin)
  if (url.origin !== self.location.origin) return url.href

  if (url.pathname === '/record') {
    return `${url.origin}/raid${url.search}${url.hash}`
  }

  const userRecordMatch = url.pathname.match(/^\/record\/user\/([^/?#]+)$/)
  const recordMatch = url.pathname.match(/^\/record\/([^/?#]+)$/)
  const raidId = userRecordMatch?.[1] ?? recordMatch?.[1]
  if (raidId) {
    return `${url.origin}/raid/${raidId}`
  }

  return url.href
}

self.addEventListener('push', (event) => {
  if (!event.data) return

  let payload
  try {
    payload = event.data.json()
  } catch {
    payload = { title: '알림', body: event.data.text(), url: '/' }
  }

  const title = payload.title ?? '쓰레기 거북이'
  const options = {
    body: payload.body ?? '',
    icon: payload.icon ?? '/favicon.png',
    badge: payload.badge ?? '/favicon.png',
    data: { url: normalizeNotificationUrl(payload.url ?? payload.data?.linkUrl ?? payload.data?.url ?? '/') },
  }

  event.waitUntil(self.registration.showNotification(title, options))
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()

  const targetUrl = normalizeNotificationUrl(event.notification.data?.url ?? '/')

  event.waitUntil(
    clients
      .matchAll({ type: 'window', includeUncontrolled: true })
      .then((clientList) => {
        for (const client of clientList) {
          if (client.url === targetUrl && 'focus' in client) {
            return client.focus()
          }
        }
        if (clients.openWindow) {
          return clients.openWindow(targetUrl)
        }
      }),
  )
})
