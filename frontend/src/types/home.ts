export interface Location {
  name: string | null
  lat: number | null
  lng: number | null
}

export interface ActiveRaidSummary {
  raidId: string
  type: string
  title: string
  location: Location
  capacity: number | null
  verifiedParticipants: number
  startAt: string
  endAt: string
}

export interface RobotSummary {
  robotCode: string
  name: string
  location: Location
}

/** 백엔드 홈 composite 응답 (raw) — Home Service API v1 */
export interface HomeActiveResponse {
  hasActiveRaid: boolean
  todayStats: {
    totalCollected: number
    totalParticipants: number
  }
  cumulativeStats?: {
    officialCollectedCount: number
    officialParticipantCount?: number
  }
  activeRaid: ActiveRaidSummary | null
  robots: RobotSummary[]
  mottoMessage: string
}
