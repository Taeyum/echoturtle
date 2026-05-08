/* Service Worker for Web Push Notifications */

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
    data: { url: payload.url ?? payload.data?.linkUrl ?? payload.data?.url ?? '/' },
  }

  event.waitUntil(self.registration.showNotification(title, options))
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()

  const targetUrl = event.notification.data?.url ?? '/'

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
