import { apiClient } from './client'
import { uploadApi } from './upload'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import type { Raid, RaidParticipant, HeatmapPoint, RaidPhoto, PagedResponse, ShareResponse } from '@/types'

export const raidApi = {
  // 거북이 클린업 (공식 레이드)
  getOfficialRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<Raid>>('/raids/official', { params })
      .then((r) => toPagedResponse(r.data)),

  // 시민 클린업
  getCitizenRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<Raid>>('/raids/citizen', { params })
      .then((r) => toPagedResponse(r.data)),

  getCurrent: () =>
    apiClient.get<Raid | null>('/raids/current'),

  getDetail: (raidId: string) =>
    apiClient.get<Raid>(`/raids/${raidId}`),

  getHeatmap: (raidId: string, category = 'all') =>
    apiClient.get<HeatmapPoint[]>(`/raids/${raidId}/heatmap`, { params: { category } }),

  // 사진 엔드포인트는 백엔드가 cursor pagination 사용 — page envelope 미적용
  getPhotos: (raidId: string, params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<RaidPhoto>>(`/raids/${raidId}/photos`, { params }),

  uploadPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'OFFICIAL')
    return uploadApi.upload(formData)
  },

  shareRaid: (raidId: string) =>
    apiClient.post<ShareResponse>(`/raids/${raidId}/share`),

  // 시민 클린업 상세/생성 (참여 sub-action 은 participation 모듈로 이전됨)
  getUserRaidDetail: (raidId: string) =>
    apiClient.get<Raid>(`/user-raids/${raidId}`),

  createUserRaid: (body: {
    title: string
    description: string
    location: string
    lat: number
    lng: number
    scheduledAt: string
    endsAt: string
    targetCount: number
  }) => apiClient.post<Raid>('/user-raids', body),

  getUserRaidPhotos: (raidId: string, params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<RaidPhoto>>(`/user-raids/${raidId}/photos`, { params }),

  uploadUserRaidPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'CITIZEN')
    return uploadApi.upload(formData)
  },

  // 내 클린업 — 백엔드 신규 경로 /raids/me 로 정렬
  getMyRaids: (params?: { type?: 'all' | 'OFFICIAL' | 'CITIZEN'; status?: 'upcoming' | 'completed'; page?: number }): Promise<PagedResponse<Raid & { myStatus: RaidParticipant }>> =>
    apiClient
      .get<PageResponse<Raid & { myStatus: RaidParticipant }>>('/raids/me', { params })
      .then((r) => toPagedResponse(r.data)),
}
