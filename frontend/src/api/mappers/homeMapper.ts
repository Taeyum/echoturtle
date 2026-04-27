import type { HomeStatus, RobotStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'

/** 신규 BE 응답을 기존 화면이 사용하는 HomeStatus 형태로 어댑팅. */
export function toHomeStatus(res: HomeActiveResponse): HomeStatus {
  return {
    raid: {
      isActive: res.hasActiveRaid,
      currentRaid: null,
      upcomingRaid: null,
    },
    summary: {
      mode: 'today',
      collectedCount: res.todayStats?.totalCollected ?? 0,
      participantCount: res.todayStats?.totalParticipants ?? 0,
    },
    turtles: res.robots.map((r) => ({
      robotCode: r.robotCode,
      name: r.name,
      lat: r.location.lat ?? 0,
      lng: r.location.lng ?? 0,
      batteryPercent: 0,
      storagePercent: 0,
      status: 'idle' as RobotStatus,
      updatedAt: new Date().toISOString(),
    })),
    activeUserRaids: [],
  }
}
