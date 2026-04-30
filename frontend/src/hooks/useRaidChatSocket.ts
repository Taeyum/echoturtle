import { useCallback, useEffect, useRef, useState } from 'react'
import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { raidApi, type ChatMessageResponse } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ApiError } from '@/types/error'

export interface RaidChatMessage {
  messageId: string
  raidId: string
  senderId: string
  senderNickname: string
  avatarEmoji: string
  content: string
  sentAt: string
}

const CHAT_WS_URL = import.meta.env.VITE_CHAT_WS_URL

function resolveChatWsUrl() {
  if (CHAT_WS_URL) return CHAT_WS_URL

  const apiBase = import.meta.env.VITE_API_BASE_URL
  if (!apiBase || apiBase.startsWith('/')) return '/ws/chat'

  const baseUrl = new URL(apiBase)
  return `${baseUrl.origin}/ws/chat`
}

function buildAvatarEmoji(senderId: string) {
  const pool = ['🐢', '🌊', '🌿', '✨', '🫧', '💚']
  let seed = 0
  for (let i = 0; i < senderId.length; i += 1) seed += senderId.charCodeAt(i)
  return pool[seed % pool.length]
}

function normalizeMessage(message: Partial<ChatMessageResponse> & { raidId?: string }): RaidChatMessage | null {
  if (!message.messageId || !message.raidId || !message.senderNickname || !message.content || !message.sentAt) {
    return null
  }

  return {
    messageId: String(message.messageId),
    raidId: String(message.raidId),
    senderId: String(message.senderId ?? 'unknown'),
    senderNickname: String(message.senderNickname),
    avatarEmoji: buildAvatarEmoji(String(message.senderId ?? 'unknown')),
    content: String(message.content),
    sentAt: String(message.sentAt),
  }
}

function parseStompMessage(frame: IMessage): RaidChatMessage | null {
  try {
    const payload = JSON.parse(frame.body) as Partial<ChatMessageResponse> & { raidId?: string }
    return normalizeMessage(payload)
  } catch {
    return null
  }
}

export function useRaidChatSocket({ raidId, enabled }: { raidId: string; enabled: boolean }) {
  const accessToken = useAuthStore((s) => s.accessToken)

  const [messages, setMessages] = useState<RaidChatMessage[]>([])
  const [connected, setConnected] = useState(false)
  const [sendError, setSendError] = useState<string | null>(null)

  const clientRef = useRef<Client | null>(null)
  const subscriptionRef = useRef<StompSubscription | null>(null)
  const seenIdsRef = useRef<Set<string>>(new Set())

  const appendMessage = useCallback((next: RaidChatMessage) => {
    if (next.raidId !== raidId || seenIdsRef.current.has(next.messageId)) return
    seenIdsRef.current.add(next.messageId)
    setMessages((prev) => [...prev, next])
  }, [raidId])

  const clearSendError = useCallback(() => {
    setSendError(null)
  }, [])

  useEffect(() => {
    if (!enabled || !raidId) {
      setMessages([])
      seenIdsRef.current.clear()
      return
    }

    let cancelled = false

    raidApi.getChatMessages(raidId, { limit: 50 })
      .then((res) => {
        if (cancelled) return
        const next = res.data.messages
          .map((message) => normalizeMessage({ ...message, raidId }))
          .filter((message): message is RaidChatMessage => message !== null)
          .reverse()

        seenIdsRef.current.clear()
        next.forEach((message) => seenIdsRef.current.add(message.messageId))
        setMessages(next)
        setSendError(null)
      })
      .catch(() => {
        if (!cancelled) setMessages([])
      })

    return () => {
      cancelled = true
    }
  }, [enabled, raidId])

  useEffect(() => {
    if (!enabled || !raidId) return

    const client = new Client({
      webSocketFactory: () => new SockJS(resolveChatWsUrl()),
      connectHeaders: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnected(true)
        subscriptionRef.current?.unsubscribe()
        subscriptionRef.current = client.subscribe(`/topic/raids/${raidId}/messages`, (frame) => {
          const next = parseStompMessage(frame)
          if (next) appendMessage(next)
        })
      },
      onStompError: () => {
        setConnected(false)
      },
      onWebSocketClose: () => {
        setConnected(false)
      },
      onDisconnect: () => {
        setConnected(false)
      },
    })

    clientRef.current = client
    client.activate()

    return () => {
      subscriptionRef.current?.unsubscribe()
      subscriptionRef.current = null
      client.deactivate()
      clientRef.current = null
      setConnected(false)
    }
  }, [accessToken, appendMessage, enabled, raidId])

  const canSend = enabled && connected

  const sendMessage = useCallback(async (payload: { text: string }) => {
    const text = payload.text.trim()
    if (!text) return false

    try {
      const res = await raidApi.sendChatMessage(raidId, { content: text })
      const next = normalizeMessage(res.data)
      if (next) appendMessage(next)
      setSendError(null)
      return true
    } catch (error) {
      if (error instanceof ApiError) {
        setSendError(error.message)
      } else {
        setSendError('채팅 전송 중 오류가 발생했습니다.')
      }
      return false
    }
  }, [appendMessage, raidId])

  return { messages, connected, canSend, sendMessage, sendError, clearSendError }
}
