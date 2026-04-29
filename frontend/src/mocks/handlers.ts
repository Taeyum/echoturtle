import { http, HttpResponse } from 'msw'
import { notificationFixtures } from './notification-fixtures'

const BASE = '/api/v1'

export const handlers = [
  http.get(`${BASE}/notifications`, ({ request }) => {
    const url = new URL(request.url)
    const cursor = url.searchParams.get('cursor')
    const size = Number(url.searchParams.get('size') ?? 20)
    const filter = url.searchParams.get('filter') === 'unread' ? 'unread' : 'all'
    return HttpResponse.json(notificationFixtures.listByCursor(cursor, size, filter))
  }),
  http.get(`${BASE}/notifications/unread-count`, () =>
    HttpResponse.json({ count: notificationFixtures.unreadCount() }),
  ),
  http.post(`${BASE}/notifications/:notificationId/read`, ({ params }) =>
    HttpResponse.json(notificationFixtures.markRead(String(params.notificationId))),
  ),
  http.post(`${BASE}/notifications/read-all`, () =>
    HttpResponse.json(notificationFixtures.markAllRead()),
  ),
  http.get(`${BASE}/users/me/notification-preferences`, () =>
    HttpResponse.json(notificationFixtures.preference()),
  ),
  http.patch(`${BASE}/users/me/notification-preferences`, async ({ request }) => {
    const patch = (await request.json()) as Record<string, boolean>
    return HttpResponse.json(notificationFixtures.applyPreferencePatch(patch))
  }),
  http.get(`${BASE}/push-subscriptions/vapid-public-key`, () =>
    HttpResponse.json({ vapidKeyId: 'vapid-2026-04', publicKey: 'BNcRdr...' }),
  ),
  http.post(`${BASE}/push-subscriptions`, () =>
    HttpResponse.json(notificationFixtures.subscribePushOnce(), { status: 201 }),
  ),
  http.delete(`${BASE}/push-subscriptions/:subscriptionId`, ({ params }) =>
    HttpResponse.json(notificationFixtures.revokePush(String(params.subscriptionId))),
  ),
]
