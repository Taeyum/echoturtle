import { apiClient } from './client'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import { toCitizenRecordDetail, toRaid, type RawRaidResponse } from './mappers/raidMapper'
import { fromApiVisibility, toApiVisibility } from './mappers/visibilityMapper'
import type {
  ChatPhotoResponse,
  HeatmapDetailResponse,
  PagedResponse,
  RecordListItem,
  ShareResponse,
  Visibility,
} from '@/types'

interface ChatPhotoPresignedResponse {
  photoId: string
  objectKey: string
  uploadUrl: string
  expiresIn: number
}

interface RawChatPhotoResponse {
  photoId: string
  imageUrl: string
  visibility: 'PUBLIC' | 'RAID_ONLY'
  uploadedAt: string
}

interface RawShareResponse {
  participationId: string
  raidId: string
  raidTitle: string
  raidLocationName: string
  userDisplayName: string
  verifiedAt: string
  shareImageUrl: string | null
}

export const recordApi = {
  getOfficialRecords: (params?: { page?: number; size?: number }): Promise<PagedResponse<RecordListItem>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raid-records/official', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return {
          ...page,
          items: page.items.map((item) => {
            const raid = toRaid(item)
            return {
              raidId: raid.raidId,
              title: raid.title,
              location: raid.location,
              scheduledAt: raid.scheduledAt,
              status: raid.status,
              raidType: raid.raidType,
              participantCount: raid.participantCount,
              collectedCount: raid.collectedCount,
              uncollectedCount: raid.uncollectedCount,
              hostUserId: raid.hostUserId,
              hostNickname: raid.hostNickname,
            }
          }),
        }
      }),

  getCitizenRecords: (params?: { page?: number; size?: number }): Promise<PagedResponse<RecordListItem>> =>
    apiClient
      .get<PageResponse<RawRaidResponse>>('/raid-records/citizen', { params })
      .then((r) => {
        const page = toPagedResponse(r.data)
        return {
          ...page,
          items: page.items.map((item) => {
            const raid = toRaid(item)
            return {
              raidId: raid.raidId,
              title: raid.title,
              location: raid.location,
              scheduledAt: raid.scheduledAt,
              status: raid.status,
              raidType: raid.raidType,
              participantCount: raid.participantCount,
              collectedCount: raid.collectedCount,
              uncollectedCount: raid.uncollectedCount,
              hostUserId: raid.hostUserId,
              hostNickname: raid.hostNickname,
            }
          }),
        }
      }),

  getCitizenRecordDetail: (raidId: string) =>
    apiClient
      .get<RawRaidResponse>(`/raid-records/citizen/${raidId}`)
      .then((r) => ({ ...r, data: toCitizenRecordDetail(r.data) })),

  getOfficialHeatmap: (raidId: string, params?: { trashType?: string }) =>
    apiClient.get<HeatmapDetailResponse>(`/heatmaps/${raidId}`, { params }),

  getRaidPhotos: (raidId: string) =>
    apiClient
      .get<{ photos: RawChatPhotoResponse[] }>(`/chat/raids/${raidId}/photos`)
      .then((r) => ({
        ...r,
        data: {
          photos: r.data.photos.map((photo) => ({
            ...photo,
            visibility: fromApiVisibility(photo.visibility),
          })),
        },
      })),

  getShareCard: (participationId: string) =>
    apiClient.get<RawShareResponse>(`/participations/${participationId}/share-card`).then((r) => ({
      ...r,
      data: {
        participationId: r.data.participationId,
        raidId: r.data.raidId,
        shareTitle: r.data.raidTitle,
        shareText: `${r.data.userDisplayName}님이 ${r.data.raidTitle} 참여를 인증했어요.`,
        shareImageUrl: r.data.shareImageUrl,
        raidStats: {
          collectedCount: 0,
          participantCount: 0,
          turtlesSaved: 0,
        },
        motivationMessage: `${r.data.userDisplayName}님이 바다를 지키는 활동에 함께했어요.`,
        copyText: `${r.data.raidTitle} ${window.location.origin}/share/${r.data.participationId}`,
      } satisfies ShareResponse,
    })),

  getPhotoBlob: (imageUrl: string) =>
    apiClient.get<Blob>(imageUrl, { responseType: 'blob' }),

  uploadRaidPhoto: async (raidId: string, file: File, visibility: Visibility) => {
    const { data: presigned } = await apiClient.post<ChatPhotoPresignedResponse>(
      `/chat/raids/${raidId}/photos/presigned`,
      {
        contentType: file.type || 'application/octet-stream',
        visibility: toApiVisibility(visibility),
      },
    )

    const uploadResponse = await fetch(presigned.uploadUrl, {
      method: 'PUT',
      headers: { 'Content-Type': file.type || 'application/octet-stream' },
      body: file,
    })

    if (!uploadResponse.ok) {
      throw new Error('PHOTO_UPLOAD_FAILED')
    }

    const { data: confirmed } = await apiClient.post<RawChatPhotoResponse>(
      `/chat/raids/${raidId}/photos/${presigned.photoId}/confirm`,
      { objectKey: presigned.objectKey },
    )

    return {
      ...confirmed,
      visibility: fromApiVisibility(confirmed.visibility),
    } satisfies ChatPhotoResponse
  },
}
