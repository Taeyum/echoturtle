import { apiClient } from './client'
import type { User, NotificationSettings, Notification, PagedResponse } from '@/types'

export const userApi = {
  getMe: () =>
    apiClient.get<User>('/users/me'),

  updateProfile: (patch: { nickname?: string; profileImageUrl?: string }) =>
    apiClient.patch<User>('/users/me', patch),

  updateNotifications: (settings: Partial<NotificationSettings>) =>
    apiClient.patch('/users/me/notifications', settings),

  deleteAccount: () =>
    apiClient.delete('/users/me'),

  getUnreadCount: () =>
    apiClient.get<{ count: number }>('/notifications/unread-count'),

  getNotifications: (params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<Notification>>('/notifications', { params }),

  readNotification: (notificationId: string) =>
    apiClient.patch(`/notifications/${notificationId}/read`),

  readAllNotifications: () =>
    apiClient.post('/notifications/read-all'),
}
