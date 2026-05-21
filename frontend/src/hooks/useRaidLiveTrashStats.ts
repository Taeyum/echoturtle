import { useEffect, useMemo, useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { raidApi } from '@/api/raid'
import { apiClient } from '@/api/client'
import { useAuthStore } from '@/stores/useAuthStore'
import type { RaidLiveTrashStats, RaidLiveTrashTypeCount } from '@/types'

const FALLBACK_LABELS: Record<string, string> = {
  cigarette: '담배꽁초',
  bottle_cap: '병뚜껑',
  plastic_bag: '비닐봉지',
  paper: '종이',
  plastic_bottle: '플라스틱 병',
  can: '캔',
  plastic_container: '플라스틱 용기',
  styrofoam: '스티로폼',
  glass_bottle: '유리병',
}

const MOCK_SSE_TICKET = 'mock-sse-ticket'

const MOCK_TRASH_EVENTS: Array<Pick<TrashDetectedPayload, 'classId' | 'className'>> = [
  { classId: 4, className: 'plastic_bottle' },
  { classId: 5, className: 'can' },
  { classId: 3, className: 'paper' },
  { classId: 2, className: 'plastic_bag' },
  { classId: 0, className: 'cigarette' },
]

interface TrashDetectedPayload {
  raidId: string
  detectionId: string
  classId: number
  className: string
  confidence: number
  detectionStatus: string
  observedAt: string
  receivedAt: string
}

function resolveApiUrl(path: string) {
  const baseURL = apiClient.defaults.baseURL ?? '/api/v1'
  if (/^https?:\/\//i.test(baseURL)) {
    return `${baseURL.replace(/\/$/, '')}${path}`
  }
  return `${baseURL.replace(/\/$/, '')}${path}`
}

function normalizeItem(item: RaidLiveTrashTypeCount): RaidLiveTrashTypeCount {
  return {
    classId: Number(item.classId),
    className: item.className,
    label: item.label || FALLBACK_LABELS[item.className] || item.className,
    count: Number(item.count),
  }
}

function buildEmptyStats(raidId: string): RaidLiveTrashStats {
  return {
    raidId,
    totalCount: 0,
    collectionByType: [],
    updatedAt: new Date().toISOString(),
  }
}

function applyDetectedEvent(prev: RaidLiveTrashStats, payload: TrashDetectedPayload): RaidLiveTrashStats {
  if (payload.detectionStatus === 'LOST') return prev

  let found = false
  const collectionByType = prev.collectionByType.map((item) => {
    if (item.classId !== payload.classId) return item
    found = true
    return { ...item, count: item.count + 1 }
  })

  if (!found) {
    collectionByType.push({
      classId: payload.classId,
      className: payload.className,
      label: FALLBACK_LABELS[payload.className] || payload.className,
      count: 1,
    })
  }

  return {
    raidId: prev.raidId,
    totalCount: prev.totalCount + 1,
    collectionByType: collectionByType.sort((a, b) => b.count - a.count),
    updatedAt: payload.receivedAt || new Date().toISOString(),
  }
}

export function useRaidLiveTrashStats(raidId: string, enabled: boolean) {
  const isLoggedIn = useAuthStore((state) => state.isLoggedIn())
  const queryClient = useQueryClient()
  const [stats, setStats] = useState<RaidLiveTrashStats>(() => buildEmptyStats(raidId))
  const [lastDetected, setLastDetected] = useState<TrashDetectedPayload | null>(null)
  const [streamConnected, setStreamConnected] = useState(false)
  const lastEventIdRef = useRef<string | null>(null)

  const query = useQuery({
    queryKey: ['raid', raidId, 'live-trash-stats'],
    queryFn: async () => {
      const response = await raidApi.getLiveTrashStats(raidId)
      return {
        ...response.data,
        collectionByType: response.data.collectionByType.map(normalizeItem),
      }
    },
    enabled: enabled && !!raidId,
    staleTime: 10_000,
  })

  useEffect(() => {
    if (!enabled || !raidId) {
      setStats(buildEmptyStats(raidId))
      setLastDetected(null)
      setStreamConnected(false)
      lastEventIdRef.current = null
      return
    }
    if (query.data) {
      setStats(query.data)
    }
  }, [enabled, query.data, raidId])

  useEffect(() => {
    if (!enabled || !raidId || !isLoggedIn) {
      setStreamConnected(false)
      return
    }

    let eventSource: EventSource | null = null
    let mockTimer: number | null = null
    let retryTimer: number | null = null
    let cancelled = false
    setStreamConnected(false)

    const applyRealtimePayload = (payload: TrashDetectedPayload) => {
      lastEventIdRef.current = payload.detectionId
      setStats((prev) => applyDetectedEvent(prev, payload))
      queryClient.setQueryData<RaidLiveTrashStats>(
        ['raid', raidId, 'live-trash-stats'],
        (prev) => applyDetectedEvent(prev ?? buildEmptyStats(raidId), payload),
      )
      void queryClient.invalidateQueries({ queryKey: ['raid', raidId, 'live-trash-photos', payload.classId] })
      setLastDetected(payload)
    }

    // SSE ticket 은 1회 소비라 reconnect 시 매번 새 ticket 발급 필요.
    // EventSource 의 자동 reconnect 는 같은 URL(같은 ticket) 을 재사용해 BE 403 을 유발하므로
    // onerror 에서 명시적으로 close → 새 ticket 발급 → 새 EventSource 생성 패턴으로 처리한다.
    const connect = () => {
      if (cancelled) return
      raidApi.issueSseTicket(raidId)
        .then((response) => {
          if (cancelled) return
          if (response.data.ticket === MOCK_SSE_TICKET) {
            setStreamConnected(true)
            mockTimer = window.setInterval(() => {
              const event = MOCK_TRASH_EVENTS[Math.floor(Math.random() * MOCK_TRASH_EVENTS.length)]
              const now = new Date().toISOString()
              const payload: TrashDetectedPayload = {
                raidId,
                detectionId: crypto.randomUUID(),
                classId: event.classId,
                className: event.className,
                confidence: 0.95,
                detectionStatus: 'DETECTED',
                observedAt: now,
                receivedAt: now,
              }
              applyRealtimePayload(payload)
            }, 1800)
            return
          }
          const params = new URLSearchParams({ ticket: response.data.ticket })
          if (lastEventIdRef.current) params.set('lastEventId', lastEventIdRef.current)
          eventSource = new EventSource(resolveApiUrl(`/raids/${raidId}/trash-stream?${params.toString()}`), {
            withCredentials: true,
          })
          eventSource.onopen = () => setStreamConnected(true)
          eventSource.onerror = () => {
            setStreamConnected(false)
            eventSource?.close()
            eventSource = null
            if (!cancelled) {
              retryTimer = window.setTimeout(connect, 3000)
            }
          }
          eventSource.addEventListener('trash-detected', (event) => {
            const message = event as MessageEvent<string>
            const payload = JSON.parse(message.data) as TrashDetectedPayload
            if (payload.raidId !== raidId) return
            applyRealtimePayload({
              ...payload,
              detectionId: message.lastEventId || payload.detectionId,
            })
          })
        })
        .catch(() => {
          setStreamConnected(false)
          // ticket 발급 자체 실패 시 일정 시간 후 재시도 — REST stats 는 그대로 렌더된다.
          if (!cancelled) {
            retryTimer = window.setTimeout(connect, 5000)
          }
        })
    }
    connect()

    return () => {
      cancelled = true
      setStreamConnected(false)
      if (mockTimer) window.clearInterval(mockTimer)
      if (retryTimer) window.clearTimeout(retryTimer)
      eventSource?.close()
    }
  }, [enabled, isLoggedIn, queryClient, raidId])

  const sortedStats = useMemo<RaidLiveTrashStats>(() => ({
    ...stats,
    collectionByType: [...stats.collectionByType].sort((a, b) => b.count - a.count),
  }), [stats])

  return {
    stats: sortedStats,
    lastDetected,
    isLoading: query.isLoading,
    isRealtime: streamConnected,
  }
}
