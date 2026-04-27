import { apiClient } from './client'
import { FEATURES } from '@/config/features'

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

const noopUpsertResponse = {
  data: { subscriptionId: '', message: '' } as PushSubscriptionResponse,
}

const noopDeleteResponse = {
  data: { message: '' } as { message: string },
}

export const pushApi = {
  upsertSubscription: (body: PushSubscriptionRequest) =>
    FEATURES.push
      ? apiClient.post<PushSubscriptionResponse>('/push/subscriptions', body)
      : Promise.resolve(noopUpsertResponse),

  deleteSubscription: (subscriptionId: string) =>
    FEATURES.push
      ? apiClient.delete<{ message: string }>(`/push/subscriptions/${subscriptionId}`)
      : Promise.resolve(noopDeleteResponse),
}
