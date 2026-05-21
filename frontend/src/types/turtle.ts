import type { TurtleStage } from '@/types'

export type { TurtleStage }

export type ActivityType =
  | 'PARTICIPATION_APPLIED'
  | 'PARTICIPATION_VERIFIED'
  | 'RAID_COMPLETED'
  | 'PHOTO_UPLOADED'
  | 'HOST_BONUS_AWARDED'
  | 'BADGE_AWARDED'
  | 'RETRY_EXCEEDED'

export interface TurtleStatsResponse {
  userId: string
  level: number
  exp: number
  expToNextLevel: number
  totalPickups: number
  totalPoints: number
}

export interface TurtleActivityResponse {
  logId: string
  activityType: ActivityType
  refId: string | null
  earnedPoints: number
  description: string
  occurredAt: string
}

export interface TurtleActivityCursorResponse {
  activities: TurtleActivityResponse[]
  nextCursor: string | null
  hasNext: boolean
}

export interface TurtleBadgeResponse {
  id: string
  code: string
  title: string
  description: string
  iconUrl: string | null
  pointThreshold: number
  owned: boolean
  awardedAt: string | null
}

export interface CumulativeRankingEntryResponse {
  userId: string
  nickname: string
  profileImageUrl: string | null
  rank: number
  points: number
}

export interface CumulativeRankingResponse {
  snapshotDate: string
  entries: CumulativeRankingEntryResponse[]
  myEntry: CumulativeRankingEntryResponse | null
}

export interface MyTurtle {
  turtleId: string
  level: number
  stage: TurtleStage
  stageName: string
  currentExp: number
  nextLevelExp: number
  totalPoints: number
  totalPickups: number
}

export interface TurtleActivity {
  activityId: string
  type: ActivityType
  description: string
  points: number
  createdAt: string
}

export interface TurtleBadge {
  badgeId: string
  code: string
  title: string
  description: string
  iconUrl: string | null
  pointThreshold: number
  earned: boolean
  earnedAt: string | null
}

export interface CumulativeRankingEntry {
  userId: string
  nickname: string
  profileImageUrl: string | null
  rank: number
  points: number
}

export interface CumulativeRanking {
  snapshotDate: string
  entries: CumulativeRankingEntry[]
  myEntry: CumulativeRankingEntry | null
}
