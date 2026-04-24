import { useCallback, useEffect, useRef, useState } from 'react'
import { SOCKET_EVENTS, SOCKET_URL } from '@/constants/socket'

export interface RaidChatMessage {
  id: string
  raidId: string
  userId: string
  nickname: string
  avatarEmoji: string
  text: string
  sentAt: string
}

interface IncomingSocketPayload {
  event?: string
  data?: Record<string, unknown>
}

const CHAT_SOCKET_URL = import.meta.env.VITE_CHAT_SOCKET_URL ?? SOCKET_URL

function normalizeMessage(data: Record<string, unknown>): RaidChatMessage | null {
  const rawId = data.messageId ?? data.id ?? data.clientMessageId
  const rawRaidId = data.raidId
  const rawUserId = data.userId ?? 'unknown'
  const rawNickname = data.nickname ?? '익명 참여자'
  const rawAvatarEmoji = data.avatarEmoji ?? '🐢'
  const rawText = data.text ?? data.message ?? data.content
  const rawSentAt = data.sentAt ?? data.createdAt ?? new Date().toISOString()

  if (!rawId || !rawRaidId || !rawText) return null

  return {
    id: String(rawId),
    raidId: String(rawRaidId),
    userId: String(rawUserId),
    nickname: String(rawNickname),
    avatarEmoji: String(rawAvatarEmoji),
    text: String(rawText),
    sentAt: String(rawSentAt),
  }
}

export function useRaidChatSocket({ raidId, enabled }: { raidId: string; enabled: boolean }) {
  const [messages, setMessages] = useState<RaidChatMessage[]>([])
  const [connected, setConnected] = useState(false)

  const wsRef = useRef<WebSocket | null>(null)
  const reconnectTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const connectRef = useRef<() => void>(() => {})
  const retryRef = useRef(0)
  const mountedRef = useRef(false)

  const seenIdsRef = useRef<Set<string>>(new Set())

  const appendMessage = useCallback((next: RaidChatMessage) => {
    if (seenIdsRef.current.has(next.id)) return
    seenIdsRef.current.add(next.id)
    setMessages((prev) => [...prev, next])
  }, [])

  const connect = useCallback(() => {
    if (!enabled || !raidId || !mountedRef.current) return

    const ws = new WebSocket(CHAT_SOCKET_URL)
    wsRef.current = ws

    ws.onopen = () => {
      retryRef.current = 0
      setConnected(true)
      ws.send(JSON.stringify({ event: 'chat_join', data: { raidId } }))
    }

    ws.onmessage = (ev) => {
      try {
        const parsed = JSON.parse(ev.data as string) as IncomingSocketPayload
        if (parsed.event !== SOCKET_EVENTS.CHAT_MESSAGE) return
        const data = parsed.data ?? {}
        const message = normalizeMessage(data)
        if (!message) return
        if (message.raidId !== raidId) return
        appendMessage(message)
      } catch {
        // ignore malformed message
      }
    }

    ws.onerror = () => {
      ws.close()
    }

    ws.onclose = () => {
      setConnected(false)
      if (!mountedRef.current || !enabled) return
      const delay = Math.min(1000 * 2 ** retryRef.current, 15000)
      retryRef.current += 1
      reconnectTimerRef.current = setTimeout(() => connectRef.current(), delay)
    }
  }, [appendMessage, enabled, raidId])

  useEffect(() => {
    connectRef.current = connect
  }, [connect])

  useEffect(() => {
    if (!enabled) return
    mountedRef.current = true
    connect()

    return () => {
      mountedRef.current = false
      setConnected(false)
      if (reconnectTimerRef.current) clearTimeout(reconnectTimerRef.current)
      wsRef.current?.close()
    }
  }, [connect, enabled])

  const canSend = enabled && connected

  const sendMessage = useCallback((payload: {
    userId: string
    nickname: string
    avatarEmoji?: string
    text: string
  }) => {
    if (!wsRef.current || wsRef.current.readyState !== WebSocket.OPEN) return false

    const clientMessageId = `local-${Date.now()}-${Math.floor(Math.random() * 10000)}`
    const outgoing: RaidChatMessage = {
      id: clientMessageId,
      raidId,
      userId: payload.userId,
      nickname: payload.nickname,
      avatarEmoji: payload.avatarEmoji ?? '🐢',
      text: payload.text,
      sentAt: new Date().toISOString(),
    }
    appendMessage(outgoing)

    wsRef.current.send(JSON.stringify({
      event: SOCKET_EVENTS.CHAT_MESSAGE,
      data: {
        raidId,
        clientMessageId,
        userId: payload.userId,
        nickname: payload.nickname,
        avatarEmoji: payload.avatarEmoji ?? '🐢',
        text: payload.text,
        sentAt: outgoing.sentAt,
      },
    }))
    return true
  }, [appendMessage, raidId])

  return { messages, connected, canSend, sendMessage }
}
