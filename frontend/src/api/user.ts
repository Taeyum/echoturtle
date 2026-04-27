import { apiClient } from './client'
import type {
  Notification,
  NotificationActionResponse,
  NotificationSettings,
  PagedResponse,
  UserProfileResponse,
  UserProfileUpdateResponse,
} from '@/types'

export const userApi = {
  getMe: () =>
    apiClient.get<UserProfileResponse>('/users/me'),

  updateProfile: (patch: { nickname?: string }) =>
    apiClient.patch<UserProfileUpdateResponse>('/users/me', patch),

  updateNotifications: (settings: Partial<NotificationSettings>) =>
    apiClient.patch<NotificationActionResponse>('/users/me/notifications', settings),

  deleteAccount: () =>
    apiClient.delete('/users/me'),

  getUnreadCount: () =>
    apiClient.get<{ count: number }>('/notifications/unread-count'),

  getNotifications: (params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<Notification>>('/notifications', { params }),

  readNotification: (notificationId: string) =>
    apiClient.patch<NotificationActionResponse>(`/notifications/${notificationId}/read`),

  readAllNotifications: () =>
    apiClient.post<NotificationActionResponse>('/notifications/read-all'),
}
