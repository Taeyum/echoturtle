import { apiClient } from './client'
import { FEATURES } from '@/config/features'
import type { PushSubscriptionRequest, PushSubscriptionResponse } from '@/types/notification'

export function assertPushEnabled() {
  if (!FEATURES.pushSubscriptionApi) {
    throw new Error('PUSH_FEATURE_DISABLED')
  }
}

export const pushApi = {
  upsertSubscription: (body: PushSubscriptionRequest) => {
    assertPushEnabled()
    return apiClient.post<PushSubscriptionResponse>('/push-subscriptions', body)
  },

  deleteSubscription: (subscriptionId: string) => {
    assertPushEnabled()
    if (!subscriptionId.trim()) {
      throw new Error('PUSH_SUBSCRIPTION_ID_EMPTY')
    }
    return apiClient.delete<{ message: string }>(`/push-subscriptions/${subscriptionId}`)
  },
}
