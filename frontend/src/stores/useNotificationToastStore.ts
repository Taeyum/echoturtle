import { create } from 'zustand'
import type { NotificationDto } from '@/types/notification'

interface NotificationToastItem {
  id: string
  notification: NotificationDto
}

interface NotificationToastState {
  items: NotificationToastItem[]
  push: (notification: NotificationDto) => void
  dismiss: (id: string) => void
}

export const useNotificationToastStore = create<NotificationToastState>((set) => ({
  items: [],
  push: (notification) =>
    set((state) => {
      const nextId = notification.notificationId
      const nextItems = state.items.filter((item) => item.id !== nextId)
      nextItems.unshift({ id: nextId, notification })
      return { items: nextItems.slice(0, 3) }
    }),
  dismiss: (id) =>
    set((state) => ({
      items: state.items.filter((item) => item.id !== id),
    })),
}))
