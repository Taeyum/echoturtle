import { getBadgeLabel, TURTLE_STAGES } from '@/constants/turtle'
import type {
  CumulativeRanking,
  CumulativeRankingEntry,
  CumulativeRankingResponse,
  MyTurtle,
  TurtleActivity,
  TurtleActivityCursorResponse,
  TurtleBadge,
  TurtleBadgeResponse,
  TurtleStage,
  TurtleStatsResponse,
} from '@/types/turtle'

function resolveStage(level: number): TurtleStage {
  if (level >= 7) return 'lv7'
  if (level === 6) return 'lv6'
  if (level === 5) return 'lv5'
  if (level === 4) return 'lv4'
  if (level === 3) return 'lv3'
  if (level === 2) return 'lv2'
  return 'lv1'
}

export function toMyTurtle(res: TurtleStatsResponse): MyTurtle {
  const stage = resolveStage(res.level)

  return {
    turtleId: res.userId,
    level: res.level,
    stage,
    stageName: TURTLE_STAGES[stage].label,
    currentExp: res.exp,
    nextLevelExp: res.exp + res.expToNextLevel,
    totalPoints: res.totalPoints,
    totalPickups: res.totalPickups,
  }
}

export function toTurtleActivities(res: TurtleActivityCursorResponse): TurtleActivity[] {
  return res.activities.map((activity) => ({
    activityId: activity.logId,
    type: activity.activityType,
    description: activity.description,
    points: activity.earnedPoints,
    createdAt: activity.occurredAt,
  }))
}

export function toTurtleBadges(res: TurtleBadgeResponse[]): TurtleBadge[] {
  return res.map((badge) => ({
    badgeId: badge.id,
    code: badge.code,
    title: getBadgeLabel(badge.code),
    description: badge.description,
    iconUrl: badge.iconUrl,
    pointThreshold: badge.pointThreshold,
    earned: badge.owned,
    earnedAt: badge.awardedAt,
  }))
}

function toRankingEntry(entry: CumulativeRankingResponse['entries'][number]): CumulativeRankingEntry {
  return {
    userId: entry.userId,
    nickname: entry.nickname,
    profileImageUrl: entry.profileImageUrl,
    rank: entry.rank,
    points: entry.points,
  }
}

export function toCumulativeRanking(res: CumulativeRankingResponse): CumulativeRanking {
  return {
    snapshotDate: res.snapshotDate,
    entries: res.entries.map(toRankingEntry),
    myEntry: res.myEntry ? toRankingEntry(res.myEntry) : null,
  }
}
