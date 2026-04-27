import { http, HttpResponse } from 'msw'

const BASE = '/api/v1'

export const handlers = [
  http.post(`${BASE}/push/subscriptions`, () =>
    HttpResponse.json({
      subscriptionId: `push-sub-${Date.now()}`,
      message: '푸시 알림 구독이 등록됐어요.',
    }),
  ),
  http.delete(`${BASE}/push/subscriptions/:subscriptionId`, () =>
    HttpResponse.json({ message: '푸시 알림 구독이 해제됐어요.' }),
  ),
]
