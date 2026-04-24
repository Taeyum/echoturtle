import { apiClient } from './client'

export interface PushSubscriptionRequest {
  endpoint: string
  expirationTime: number | null
  keys: {
    p256dh: string
    auth: string
  }
}

export interface PushSubscriptionResponse {
  subscriptionId: string
  message: string
}

export const pushApi = {
  upsertSubscription: (body: PushSubscriptionRequest) =>
    apiClient.post<PushSubscriptionResponse>('/push/subscriptions', body),

  deleteSubscription: (subscriptionId: string) =>
    apiClient.delete<{ message: string }>(`/push/subscriptions/${subscriptionId}`),
}
