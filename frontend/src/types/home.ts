import type { TrashCategory } from '@/types'

export interface HomeActiveResponse {
  hasActiveRaid: boolean
  todayStats: { totalPickups: number; totalWeight: number }
  activeRaid: ActiveRaidInfo | null
  robots: RobotInfo[]
  mottoMessage: string | null
}

export interface ActiveRaidInfo {
  raidId: string
  title: string
  startedAt: string
  endsAt: string | null
  participantCount: number
  collectedCount: number
}

export interface RobotInfo {
  robotCode: string
  name: string
  location: string
  /** 카테고리는 옵션 — robot 이 마지막으로 인식한 분류가 있으면 노출 */
  lastCategory?: TrashCategory
}
