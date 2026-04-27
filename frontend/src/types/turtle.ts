import type { TurtleStage } from '@/types'

export type { TurtleStage }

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
  activityType: string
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

export interface WeeklyRankingEntryResponse {
  userId: string
  nickname: string
  rank: number
  points: number
}

export interface WeeklyRankingResponse {
  weekStart: string
  entries: WeeklyRankingEntryResponse[]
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
  type: string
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

export interface WeeklyRankingEntry {
  userId: string
  nickname: string
  rank: number
  points: number
}
