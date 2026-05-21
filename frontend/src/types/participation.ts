import type { PagedResponse } from '@/types'

export type ParticipationStatus = 'APPLIED' | 'VERIFIED' | 'CANCELLED' | 'COMPLETED'

interface ParticipationUser {
  id: string
  accountState: 'GUEST' | 'REGISTERED'
  role: string | null
  nickname: string
}

export interface ParticipationResponse {
  id: string
  raidId: string
  userId: string
  user: ParticipationUser
  actorStateAtCreation: 'GUEST' | 'REGISTERED'
  status: ParticipationStatus
  appliedAt: string
  verifiedAt: string | null
  completedAt: string | null
  cancelledAt: string | null
}

interface ParticipationRaidSummary {
  raidId: string
  title: string
  status: string
  type: string
}

export interface ParticipationHistoryItem extends ParticipationResponse {
  raid: ParticipationRaidSummary
  earnedPoints: number | null
  description: string | null
}

export type ParticipationPage = PagedResponse<ParticipationHistoryItem>
