import { apiClient } from './client'
import { uploadApi } from './upload'
import type { Raid, RaidParticipant, HeatmapPoint, RaidPhoto, PagedResponse, VerifyResponse, ShareResponse } from '@/types'

export const raidApi = {
  // 거북이 클린업
  getList: (params?: { status?: string; page?: number; size?: number }) =>
    apiClient.get<PagedResponse<Raid>>('/raids', { params }),

  getCurrent: () =>
    apiClient.get<Raid | null>('/raids/current'),

  getDetail: (raidId: string) =>
    apiClient.get<Raid>(`/raids/${raidId}`),

  getHeatmap: (raidId: string, category = 'all') =>
    apiClient.get<HeatmapPoint[]>(`/raids/${raidId}/heatmap`, { params: { category } }),

  getMyStatus: (raidId: string) =>
    apiClient.get<RaidParticipant>(`/raids/${raidId}/me`),

  getPhotos: (raidId: string, params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<RaidPhoto>>(`/raids/${raidId}/photos`, { params }),

  apply: (raidId: string) =>
    apiClient.post(`/raids/${raidId}/apply`),

  cancelApply: (raidId: string) =>
    apiClient.delete(`/raids/${raidId}/apply`),

  verify: (raidId: string, qrCode: string) =>
    apiClient.post<VerifyResponse>(`/raids/${raidId}/verify`, { qrCode }),

  uploadPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'official')
    return uploadApi.upload(formData)
  },

  shareRaid: (raidId: string) =>
    apiClient.post<ShareResponse>(`/raids/${raidId}/share`),

  // 시민 클린업
  getUserRaidList: (params?: { status?: string; page?: number; size?: number }) =>
    apiClient.get<PagedResponse<Raid>>('/user-raids', { params }),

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

  applyUserRaid: (raidId: string) =>
    apiClient.post(`/user-raids/${raidId}/apply`),

  cancelUserRaidApply: (raidId: string) =>
    apiClient.delete(`/user-raids/${raidId}/apply`),

  verifyUserRaid: (raidId: string, qrCode: string) =>
    apiClient.post<VerifyResponse>(`/user-raids/${raidId}/verify`, { qrCode }),

  getUserRaidPhotos: (raidId: string, params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<RaidPhoto>>(`/user-raids/${raidId}/photos`, { params }),

  uploadUserRaidPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'user')
    return uploadApi.upload(formData)
  },

  // 내 클린업
  getMyRaids: (params?: { type?: 'all' | 'official' | 'user'; status?: 'upcoming' | 'completed'; page?: number }) =>
    apiClient.get<PagedResponse<Raid & { myStatus: RaidParticipant }>>('/me/raids', { params }),
}
