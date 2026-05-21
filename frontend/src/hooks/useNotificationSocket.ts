import { useEffect, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import type { NotificationDto } from '@/types/notification'
import { useNotificationToastStore } from '@/stores/useNotificationToastStore'
import { useAuthStore } from '@/stores/useAuthStore'

const CHAT_WS_URL = import.meta.env.VITE_CHAT_WS_URL

function resolveWsUrl() {
  if (CHAT_WS_URL) return CHAT_WS_URL

  const apiBase = import.meta.env.VITE_API_BASE_URL
  if (!apiBase || apiBase.startsWith('/')) return '/ws/chat'

  const baseUrl = new URL(apiBase)
  return `${baseUrl.origin}/ws/chat`
}

function parseNotificationCreated(frame: IMessage): NotificationDto | null {
  try {
    const payload = JSON.parse(frame.body) as {
      eventType?: string
      notification?: NotificationDto
    }
    if (payload.eventType !== 'NOTIFICATION_CREATED' || !payload.notification) {
      return null
    }
    return payload.notification
  } catch {
    return null
  }
}

function invalidateRealtimeDomain(queryClient: ReturnType<typeof useQueryClient>) {
  void queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
  void queryClient.invalidateQueries({ queryKey: ['raids'] })
  void queryClient.invalidateQueries({ queryKey: ['user-raids'] })
  void queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
  void queryClient.invalidateQueries({ queryKey: ['me', 'created-raids'] })
  void queryClient.invalidateQueries({ queryKey: ['official-records'] })
  void queryClient.invalidateQueries({ queryKey: ['citizen-records'] })
  void queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
}

export function useNotificationSocket(enabled: boolean) {
  const accessToken = useAuthStore((s) => s.accessToken)
  const queryClient = useQueryClient()
  const pushToast = useNotificationToastStore((s) => s.push)

  const clientRef = useRef<Client | null>(null)
  const subscriptionRef = useRef<StompSubscription | null>(null)

  useEffect(() => {
    if (!enabled || !accessToken) return

    const client = new Client({
      webSocketFactory: () => new SockJS(resolveWsUrl()),
      connectHeaders: { Authorization: `Bearer ${accessToken}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: () => {
        const latestToken = useAuthStore.getState().accessToken
        if (latestToken) {
          client.connectHeaders = { Authorization: `Bearer ${latestToken}` }
        }
      },
      onConnect: () => {
        subscriptionRef.current?.unsubscribe()
        subscriptionRef.current = client.subscribe('/user/queue/notifications', (frame) => {
          const notification = parseNotificationCreated(frame)
          if (!notification) return

          pushToast(notification)
          void queryClient.invalidateQueries({ queryKey: ['notifications', 'unread-count'] })
          void queryClient.invalidateQueries({ queryKey: ['notifications', 'list'] })
          if (notification.type === 'POINTS_EARNED') {
            void queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
            void queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
            void queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'badges'] })
          }
          if (
            notification.type === 'RAID_START' ||
            notification.type === 'RAID_END' ||
            notification.type === 'RAID_CANCELLED' ||
            notification.type === 'PARTICIPATION_APPROVED'
          ) {
            invalidateRealtimeDomain(queryClient)
          }
        })
      },
    })

    clientRef.current = client
    client.activate()

    return () => {
      subscriptionRef.current?.unsubscribe()
      subscriptionRef.current = null
      client.deactivate()
      clientRef.current = null
    }
  }, [accessToken, enabled, pushToast, queryClient])
}
