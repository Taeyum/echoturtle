import { useEffect, useRef, useState, useCallback } from 'react'
import { io, type Socket } from 'socket.io-client'
import { useQueryClient } from '@tanstack/react-query'
import { SOCKET_URL, SOCKET_EVENTS } from '@/constants/socket'
import { FEATURES } from '@/config/features'
import type { TurtleRobot, RobotStatus, HomeSummary } from '@/types'

interface TurtleMoveData {
  robotCode: string
  lat: number
  lng: number
  batteryPercent: number
  storagePercent: number
  status: RobotStatus
  updatedAt: string
}

export interface TrashCollectedData {
  robotCode: string
  lat: number
  lng: number
  category: string
  todayStats: { totalCollected: number; totalParticipants: number }
  motivationMessage: string
  occurredAt: string
}

interface RaidStatusChangeData {
  raidId: string
  raidType: string
  status: string
  changedAt: string
}

interface HomeStatusQueryData {
  summary?: HomeSummary  // query cache holds HomeStatus; summary maps todayStats from socket
}

const MOCK_CATEGORIES = ['cigarette', 'plastic', 'can', 'vinyl', 'general']

function jitter(v: number, range = 0.0006) {
  return v + (Math.random() - 0.5) * range * 2
}

function resolveSocketIoTarget(raw: string) {
  try {
    const u = new URL(raw)
    const protocol = u.protocol === 'wss:' ? 'https:' : u.protocol === 'ws:' ? 'http:' : u.protocol
    return {
      url: `${protocol}//${u.host}`,
      path: u.pathname && u.pathname !== '/' ? u.pathname : '/socket.io',
    }
  } catch {
    return { url: raw, path: '/socket.io' }
  }
}

interface Options {
  initialTurtles?: TurtleRobot[]
  enabled?: boolean
}

function useRealSocket({ initialTurtles = [], enabled = true }: Options) {
  const queryClient = useQueryClient()
  const socketRef = useRef<Socket | null>(null)

  const [turtles, setTurtles] = useState<TurtleRobot[] | null>(null)
  const [lastCollect, setLastCollect] = useState<TrashCollectedData | null>(null)

  const handleEvent = useCallback(
    (event: string, data: unknown) => {
      if (event === SOCKET_EVENTS.TURTLE_MOVE) {
        const d = data as TurtleMoveData
        setTurtles((prev) =>
          (prev ?? initialTurtles).map((t) =>
            t.robotCode === d.robotCode
              ? {
                  ...t,
                  lat: d.lat,
                  lng: d.lng,
                  batteryPercent: d.batteryPercent,
                  storagePercent: d.storagePercent,
                  status: d.status,
                  updatedAt: d.updatedAt,
                }
              : t,
          ),
        )
      }

      if (event === SOCKET_EVENTS.TRASH_COLLECTED) {
        const d = data as TrashCollectedData
        setLastCollect(d)
        queryClient.setQueriesData<HomeStatusQueryData>(
          { queryKey: ['home', 'active'] },
          (old) =>
            old
              ? {
                  ...old,
                  summary: {
                    ...(old.summary ?? { mode: 'today' as const }),
                    collectedCount: d.todayStats.totalCollected,
                    participantCount: d.todayStats.totalParticipants,
                  },
                }
              : old,
        )
        void queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
        void queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
      }

      if (event === SOCKET_EVENTS.RAID_STATUS_CHANGE) {
        const d = data as RaidStatusChangeData
        void d
        void queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
        void queryClient.invalidateQueries({ queryKey: ['raids'] })
        void queryClient.invalidateQueries({ queryKey: ['user-raids'] })
        void queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
        void queryClient.invalidateQueries({ queryKey: ['me', 'created-raids'] })
        void queryClient.invalidateQueries({ queryKey: ['official-records'] })
        void queryClient.invalidateQueries({ queryKey: ['citizen-records'] })
        void queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
      }
    },
    [initialTurtles, queryClient],
  )

  useEffect(() => {
    if (!enabled) return
    // 백엔드가 robot realtime topic 을 노출하기 전까지 실 socket 연결을 건너뛴다.
    if (!FEATURES.turtleRealtime) return

    const target = resolveSocketIoTarget(SOCKET_URL)
    const socket = io(target.url, {
      path: target.path,
      transports: ['websocket'],
      reconnection: true,
      reconnectionAttempts: Infinity,
      reconnectionDelay: 1000,
      reconnectionDelayMax: 30000,
      autoConnect: true,
    })
    socketRef.current = socket

    socket.on(SOCKET_EVENTS.TURTLE_MOVE, (data: TurtleMoveData) =>
      handleEvent(SOCKET_EVENTS.TURTLE_MOVE, data),
    )
    socket.on(SOCKET_EVENTS.TRASH_COLLECTED, (data: TrashCollectedData) =>
      handleEvent(SOCKET_EVENTS.TRASH_COLLECTED, data),
    )
    socket.on(SOCKET_EVENTS.RAID_STATUS_CHANGE, (data: RaidStatusChangeData) =>
      handleEvent(SOCKET_EVENTS.RAID_STATUS_CHANGE, data),
    )

    // Compatibility: some servers may send envelope payload through generic message event.
    socket.on('message', (payload: { event?: string; data?: unknown }) => {
      if (!payload?.event) return
      handleEvent(payload.event, payload.data)
    })

    return () => {
      socket.off()
      socket.disconnect()
      socketRef.current = null
    }
  }, [enabled, handleEvent])

  return { turtles: turtles ?? initialTurtles, lastCollect }
}

function useMockSocket({ initialTurtles = [], enabled = true }: Options) {
  const queryClient = useQueryClient()
  const countRef = useRef(247)

  const [turtles, setTurtles] = useState<TurtleRobot[] | null>(null)
  const [lastCollect, setLastCollect] = useState<TrashCollectedData | null>(null)

  useEffect(() => {
    if (!enabled) return

    const moveTimer = setInterval(() => {
      setTurtles((prev) =>
        (prev ?? initialTurtles).map((t) => ({
          ...t,
          lat: jitter(t.lat),
          lng: jitter(t.lng),
          updatedAt: new Date().toISOString(),
        })),
      )
    }, 3000)

    const collectTimer = setInterval(() => {
      setTurtles((prev) => {
        const base = prev ?? initialTurtles
        if (base.length === 0) return prev
        countRef.current += 1
        const turtle = base[Math.floor(Math.random() * base.length)]
        const category = MOCK_CATEGORIES[Math.floor(Math.random() * MOCK_CATEGORIES.length)]
        const payload: TrashCollectedData = {
          robotCode: turtle.robotCode,
          lat: turtle.lat,
          lng: turtle.lng,
          category,
          todayStats: { totalCollected: countRef.current, totalParticipants: 32 },
          motivationMessage: `오늘 거북이가 쓰레기 ${countRef.current}개를 수거했어요`,
          occurredAt: new Date().toISOString(),
        }
        setLastCollect(payload)
        queryClient.setQueriesData<HomeStatusQueryData>(
          { queryKey: ['home', 'active'] },
          (old) =>
            old
              ? {
                  ...old,
                  summary: {
                    ...(old.summary ?? { mode: 'today' as const }),
                    collectedCount: payload.todayStats.totalCollected,
                    participantCount: payload.todayStats.totalParticipants,
                  },
                }
              : old,
        )
        return base
      })
    }, 8000)

    return () => {
      clearInterval(moveTimer)
      clearInterval(collectTimer)
    }
  }, [enabled, initialTurtles, queryClient])

  return { turtles: turtles ?? initialTurtles, lastCollect }
}

const USE_MOCK = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK_SOCKET === 'true'

export function useTurtleSocket(options: Options = {}) {
  const real = useRealSocket({ ...options, enabled: options.enabled && !USE_MOCK })
  const mock = useMockSocket({ ...options, enabled: options.enabled !== false && USE_MOCK })
  return USE_MOCK ? mock : real
}
