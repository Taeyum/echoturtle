import { apiClient } from './client'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import type { ParticipationPage, ParticipationResponse, ParticipationStatus } from '@/types/participation'
import type { VerifyResponse } from '@/types'

export interface VerifyParticipationBody {
  qrToken: string
  verifiedAt: string  // ISO 8601 timestamp
}

export const participationApi = {
  apply: (raidId: string) =>
    apiClient.post<ParticipationResponse>(`/raids/${raidId}/participations`),

  cancel: (participationId: string) =>
    apiClient.delete<void>(`/participations/${participationId}`),

  verify: (participationId: string, body: VerifyParticipationBody) =>
    apiClient.patch<VerifyResponse>(`/participations/${participationId}/verify`, body),

  getById: (participationId: string) =>
    apiClient.get<ParticipationResponse>(`/participations/${participationId}`),

  getShareCard: (participationId: string) =>
    apiClient.get(`/participations/${participationId}/share-card`),

  getMyHistory: (params?: { participationStatus?: ParticipationStatus; page?: number; size?: number }) =>
    apiClient
      .get<PageResponse<ParticipationPage['items'][number]>>('/users/me/participations', { params })
      .then((r) => ({ data: toPagedResponse(r.data) })),
}
