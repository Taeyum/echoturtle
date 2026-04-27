import { apiClient } from './client'
import { uploadApi } from './upload'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import type { Raid, RaidParticipant, HeatmapPoint, PagedResponse } from '@/types'

export interface ChatMessageListResponse {
  raidId: string
  messages: Array<{
    messageId: string
    senderId?: string
    senderNickname: string
    content: string
    sentAt: string
  }>
  nextCursor: string | null
  hasMore: boolean
}

export interface SendChatMessageBody {
  content: string
}

export interface ChatMessageResponse {
  messageId: string
  raidId: string
  senderId: string
  senderNickname: string
  content: string
  sentAt: string
}

export interface ChatPhotoPresignedRequest {
  contentType: string
  visibility: 'PUBLIC' | 'PARTICIPANTS_ONLY'
}

export interface ChatPhotoPresignedResponse {
  photoId: string
  objectKey: string
  uploadUrl: string
  expiresIn: number
}

export interface ConfirmChatPhotoBody {
  objectKey: string
}

export interface ChatPhotoResponse {
  photoId: string
  imageUrl: string
  visibility: 'PUBLIC' | 'PARTICIPANTS_ONLY'
  uploadedAt: string
}

export interface ChatPhotoListResponse {
  photos: ChatPhotoResponse[]
}

export const raidApi = {
  getOfficialRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<Raid>>('/raids/official', { params })
      .then((r) => toPagedResponse(r.data)),

  getCitizenRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<Raid>>('/raids/citizen', { params })
      .then((r) => toPagedResponse(r.data)),

  getDetail: (raidId: string) =>
    apiClient.get<Raid>(`/raids/${raidId}`),

  getHeatmap: (raidId: string, category = 'all') =>
    apiClient.get<HeatmapPoint[]>(`/raids/${raidId}/heatmap`, { params: { category } }),

  getPhotos: (raidId: string) =>
    apiClient.get<ChatPhotoListResponse>(`/chat/raids/${raidId}/photos`),

  uploadPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'OFFICIAL')
    return uploadApi.upload(formData)
  },

  getUserRaidDetail: (raidId: string) =>
    apiClient.get<Raid>(`/raids/${raidId}`),

  createUserRaid: (body: {
    title: string
    description: string
    location: string
    lat: number
    lng: number
    scheduledAt: string
    endsAt: string
    targetCount: number
  }) => apiClient.post<Raid>('/raids', body),

  getUserRaidPhotos: (raidId: string) =>
    apiClient.get<ChatPhotoListResponse>(`/chat/raids/${raidId}/photos`),

  uploadUserRaidPhoto: (raidId: string, formData: FormData) => {
    formData.append('raidId', raidId)
    formData.append('raidType', 'CITIZEN')
    return uploadApi.upload(formData)
  },

  getMyRaids: (params?: { type?: 'all' | 'OFFICIAL' | 'CITIZEN'; status?: 'upcoming' | 'completed'; page?: number }): Promise<PagedResponse<Raid & { myStatus: RaidParticipant }>> =>
    apiClient
      .get<PageResponse<Raid & { myStatus: RaidParticipant }>>('/raids/me', { params })
      .then((r) => toPagedResponse(r.data)),

  getChatMessages: (raidId: string, params?: { cursor?: string; limit?: number }) =>
    apiClient.get<ChatMessageListResponse>(`/chat/raids/${raidId}/messages`, { params }),

  sendChatMessage: (raidId: string, body: SendChatMessageBody) =>
    apiClient.post<ChatMessageResponse>(`/chat/raids/${raidId}/messages`, body),

  issueChatPhotoPresigned: (raidId: string, body: ChatPhotoPresignedRequest) =>
    apiClient.post<ChatPhotoPresignedResponse>(`/chat/raids/${raidId}/photos/presigned`, body),

  confirmChatPhotoUpload: (raidId: string, photoId: string, body: ConfirmChatPhotoBody) =>
    apiClient.post<ChatPhotoResponse>(`/chat/raids/${raidId}/photos/${photoId}/confirm`, body),
}
