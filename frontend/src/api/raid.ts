import { apiClient } from './client'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import { toRaid, type RawRaidResponse } from './mappers/raidMapper'
import { fromApiVisibility } from './mappers/visibilityMapper'
import type { HostQrSession, Raid, PagedResponse, RaidLiveTrashPhotoResponse, RaidLiveTrashStats } from '@/types'

export interface ChatMessageListResponse {
  messages: Array<{
    messageId: string
    senderId: string
    senderNickname: string
    senderProfileImageUrl: string | null
    content: string
    sentAt: string
  }>
  nextCursor: string | null
  hasNext: boolean
}

export interface SendChatMessageBody {
  content: string
}

export interface ChatMessageResponse {
  messageId: string
  raidId: string
  senderId: string
  senderNickname: string
  senderProfileImageUrl: string | null
  content: string
  sentAt: string
}

export interface ChatPhotoPresignedRequest {
  contentType: string
  visibility: 'PUBLIC' | 'RAID_ONLY'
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
  visibility: 'PUBLIC' | 'RAID_ONLY'
  uploadedAt: string
}

export interface ChatPhotoListResponse {
  photos: ChatPhotoResponse[]
  nextCursor: string | null
  hasNext: boolean
}

export interface RawHostQrSessionResponse {
  qrToken: string
  hostQrUrl: string
  expiresAt: string
}

export interface RawHostQrSessionMetaResponse {
  hostQrUrl: string
  expiresAt: string
}

export type CitizenRaidExploreSort = 'LATEST' | 'DISTANCE' | 'PARTICIPANTS'

export interface CitizenRaidLocationStats {
  totalCount: number
  activeCount: number
  scheduledCount: number
  raids: Raid[]
  hotRaids: Raid[]
}

export interface SseTicketResponse {
  ticket: string
  raidId: string
  expiresAt: string
  ttlSeconds: number
}

function toHostQrSessionFromActivation(
  raw: RawHostQrSessionResponse,
  raidId: string,
): HostQrSession {
  return {
    raidId,
    status: 'ACTIVE',
    qrToken: raw.qrToken,
    hostQrUrl: raw.hostQrUrl,
    issuedAt: new Date().toISOString(),
    expiresAt: raw.expiresAt,
  }
}

function toHostQrSessionFromMeta(
  raw: RawHostQrSessionMetaResponse,
  raidId: string,
): HostQrSession {
  return {
    raidId,
    status: null,
    qrToken: null,
    hostQrUrl: raw.hostQrUrl,
    issuedAt: null,
    expiresAt: raw.expiresAt,
  }
}

export const raidApi = {
  getOfficialRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raids/official', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return { ...page, items: page.items.map(toRaid) }
      }),

  getCitizenRaids: (params?: { status?: string; page?: number; size?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raids/citizen', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return { ...page, items: page.items.map(toRaid) }
      }),

  getCitizenLocationStats: (): Promise<CitizenRaidLocationStats> =>
    apiClient
      .get<{
        totalCount: number
        activeCount: number
        scheduledCount: number
        raids: RawRaidResponse[]
        hotRaids: RawRaidResponse[]
      }>('/raids/citizen/location-stats')
      .then((r) => ({
        totalCount: r.data.totalCount,
        activeCount: r.data.activeCount,
        scheduledCount: r.data.scheduledCount,
        raids: r.data.raids.map(toRaid),
        hotRaids: r.data.hotRaids.map(toRaid),
      })),

  exploreCitizenRaids: (params?: {
    sort?: CitizenRaidExploreSort
    lat?: number
    lng?: number
    page?: number
    size?: number
  }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raids/citizen/explore', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return { ...page, items: page.items.map(toRaid) }
      }),

  getDetail: (raidId: string) =>
    apiClient.get<RawRaidResponse>(`/raids/${raidId}`).then((r) => ({ ...r, data: toRaid(r.data) })),

  getLiveTrashStats: (raidId: string) =>
    apiClient.get<RaidLiveTrashStats>(`/raids/${raidId}/trash-stats/live`),

  getLiveTrashPhotos: (raidId: string, params: { classId: number; size?: number }) =>
    apiClient.get<RaidLiveTrashPhotoResponse>(`/raids/${raidId}/trash-photos/live`, { params }),

  issueSseTicket: (raidId: string) =>
    apiClient.post<SseTicketResponse>('/sse/tickets', { raidId }),

  getHostQrSession: (raidId: string) =>
    apiClient
      .get<RawHostQrSessionMetaResponse>(`/raids/${raidId}/host-qr`)
      .then((r) => ({ ...r, data: toHostQrSessionFromMeta(r.data, raidId) })),

  activateRaid: (raidId: string) =>
    apiClient
      .post<RawHostQrSessionResponse>(`/raids/${raidId}/activation`)
      .then((r) => ({ ...r, data: toHostQrSessionFromActivation(r.data, raidId) })),

  reissueHostQr: (raidId: string) =>
    apiClient
      .post<RawHostQrSessionResponse>(`/raids/${raidId}/host-qr/reissue`)
      .then((r) => ({ ...r, data: toHostQrSessionFromActivation(r.data, raidId) })),

  completeRaid: (raidId: string) => apiClient.post<void>(`/raids/${raidId}/completion`),

  cancelRaid: (raidId: string) => apiClient.post<void>(`/raids/${raidId}/cancellation-requests`),

  getPhotos: (raidId: string) =>
    apiClient.get<ChatPhotoListResponse>(`/chat/raids/${raidId}/photos`),

  getUserRaidDetail: (raidId: string) =>
    apiClient.get<RawRaidResponse>(`/raids/${raidId}`).then((r) => ({ ...r, data: toRaid(r.data) })),

  createUserRaid: (body: {
    title: string
    description: string
    locationName: string
    locationLat: number
    locationLng: number
    scheduledAt: string
    endAt: string
    capacity: number
  }) => apiClient.post<RawRaidResponse>('/raids', body).then((r) => ({ ...r, data: toRaid(r.data) })),

  createOfficialRaid: (body: {
    title: string
    description: string
    locationName: string
    locationLat: number
    locationLng: number
    scheduledAt: string
    endAt: string
    capacity: number
  }) => apiClient.post<RawRaidResponse>('/raids/official', body).then((r) => ({ ...r, data: toRaid(r.data) })),

  updateRaid: (raidId: string, body: {
    title: string
    description: string
    locationName: string
    locationLat: number
    locationLng: number
    scheduledAt?: string
    endAt?: string
    capacity: number
  }) => apiClient.patch<RawRaidResponse>(`/raids/${raidId}`, body).then((r) => ({ ...r, data: toRaid(r.data) })),

  getUserRaidPhotos: (raidId: string) =>
    apiClient.get<ChatPhotoListResponse>(`/chat/raids/${raidId}/photos`),

  getMyRaids: (params?: { type?: 'all' | 'OFFICIAL' | 'CITIZEN'; status?: 'upcoming' | 'completed'; page?: number }): Promise<PagedResponse<Raid>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raids/me', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return { ...page, items: page.items.map(toRaid) }
      }),

  getChatMessages: (raidId: string, params?: { cursor?: string; limit?: number }) =>
    apiClient.get<ChatMessageListResponse>(`/chat/raids/${raidId}/messages`, { params }),

  sendChatMessage: (raidId: string, body: SendChatMessageBody) =>
    apiClient.post<ChatMessageResponse>(`/chat/raids/${raidId}/messages`, body),

  issueChatPhotoPresigned: (raidId: string, body: ChatPhotoPresignedRequest) =>
    apiClient.post<ChatPhotoPresignedResponse>(`/chat/raids/${raidId}/photos/presigned`, body),

  confirmChatPhotoUpload: (raidId: string, photoId: string, body: ConfirmChatPhotoBody) =>
    apiClient
      .post<ChatPhotoResponse>(`/chat/raids/${raidId}/photos/${photoId}/confirm`, body)
      .then((r) => ({
        ...r,
        data: {
          ...r.data,
          visibility: fromApiVisibility(r.data.visibility),
        },
      })),
}
