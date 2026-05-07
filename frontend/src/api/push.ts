import { apiClient } from './client'
import { FEATURES } from '@/config/features'
import type { PushSubscriptionRequest, PushSubscriptionResponse } from '@/types/notification'

const noopUpsertResponse = {
  data: { subscriptionId: '', message: '' } as PushSubscriptionResponse,
}

const noopDeleteResponse = {
  data: { message: '' } as { message: string },
}

export const pushApi = {
  upsertSubscription: (body: PushSubscriptionRequest) =>
    FEATURES.pushSubscriptionApi
      ? apiClient.post<PushSubscriptionResponse>('/push-subscriptions', body)
      : Promise.resolve(noopUpsertResponse),

  deleteSubscription: (subscriptionId: string) =>
    FEATURES.pushSubscriptionApi
      ? apiClient.delete<{ message: string }>(`/push-subscriptions/${subscriptionId}`)
      : Promise.resolve(noopDeleteResponse),
}
