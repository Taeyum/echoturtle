import { apiClient } from './client'
import type { ParticipationPage, ParticipationResponse, ParticipationStatus } from '@/types/participation'

export interface VerifyParticipationBody {
  qrToken: string
  verifiedAt: string  // ISO 8601 timestamp
}

export const participationApi = {
  apply: (raidId: number | string) =>
    apiClient.post<ParticipationResponse>(`/raids/${raidId}/participations`),

  cancel: (participationId: number | string) =>
    apiClient.delete<void>(`/participations/${participationId}`),

  verify: (participationId: number | string, body: VerifyParticipationBody) =>
    apiClient.patch<ParticipationResponse>(`/participations/${participationId}/verify`, body),

  getById: (participationId: number | string) =>
    apiClient.get<ParticipationResponse>(`/participations/${participationId}`),

  getMyHistory: (params?: { participationStatus?: ParticipationStatus; page?: number; size?: number }) =>
    apiClient.get<ParticipationPage>('/users/me/participations', { params }),
}
