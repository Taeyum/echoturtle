import type { HomeStatus, Raid, RobotStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'
import { toCurrentRaid } from './raidMapper'

export function toHomeStatus(
  res: HomeActiveResponse,
  extras?: { upcomingRaid?: Raid | null; activeUserRaids?: Raid[] },
): HomeStatus {
  const currentRaid = toCurrentRaid(res.activeRaid)

  return {
    raid: {
      isActive: res.hasActiveRaid,
      currentRaid,
      upcomingRaid: extras?.upcomingRaid ?? null,
    },
    summary: {
      mode: 'today',
      collectedCount: res.todayStats?.totalCollected ?? 0,
      officialCollectedCount: res.cumulativeStats?.officialCollectedCount ?? res.todayStats?.totalCollected ?? 0,
      officialParticipantCount: res.cumulativeStats?.officialParticipantCount ?? res.todayStats?.totalParticipants ?? 0,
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
    activeUserRaids: extras?.activeUserRaids ?? [],
  }
}
