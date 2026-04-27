import type { PagedResponse } from '@/types'

export type ParticipationStatus = 'APPLIED' | 'VERIFIED' | 'CANCELLED' | 'COMPLETED'

export interface ParticipationResponse {
  id: number
  raidId: number
  userId: number
  status: ParticipationStatus
  appliedAt: string
  verifiedAt: string | null
  cancelledAt: string | null
}

export type ParticipationPage = PagedResponse<ParticipationResponse>
