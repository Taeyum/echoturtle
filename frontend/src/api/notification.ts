import { apiClient } from './client'
import type {
  MarkReadResponse,
  NotificationListResponse,
  NotificationPreferencePatchRequest,
  NotificationPreferenceResponse,
  ReadAllResponse,
  UnreadCountResponse,
} from '@/types/notification'

export type NotificationFilter = 'all' | 'unread'

export const notificationApi = {
  list: (cursor?: string, size = 20, filter: NotificationFilter = 'all') =>
    apiClient
      .get<NotificationListResponse>('/notifications', {
        params: {
          ...(cursor ? { cursor } : {}),
          size,
          filter,
        },
      })
      .then((r) => r.data),

  getUnreadCount: () =>
    apiClient
      .get<UnreadCountResponse>('/notifications/unread-count')
      .then((r) => r.data),

  markRead: (notificationId: string) =>
    apiClient
      .post<MarkReadResponse>(`/notifications/${notificationId}/read`)
      .then((r) => r.data),

  markAllRead: () =>
    apiClient
      .post<ReadAllResponse>('/notifications/read-all')
      .then((r) => r.data),

  getPreference: () =>
    apiClient
      .get<NotificationPreferenceResponse>('/users/me/notification-preferences')
      .then((r) => r.data),

  patchPreference: (patch: NotificationPreferencePatchRequest) =>
    apiClient
      .patch<NotificationPreferenceResponse>('/users/me/notification-preferences', patch)
      .then((r) => r.data),
}
