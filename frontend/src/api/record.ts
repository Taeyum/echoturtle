import { apiClient } from './client'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import { toCitizenRecordDetail, toRaid, type RawRaidResponse } from './mappers/raidMapper'
import { fromApiVisibility, toApiVisibility } from './mappers/visibilityMapper'
import type {
  ChatPhotoResponse,
  HeatmapDetailResponse,
  OfficialRecordDetail,
  PagedResponse,
  RecordTrashPhotoCursorResponse,
  RecordListItem,
  ShareResponse,
  TrashReportType,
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
  uploaderNickname?: string | null
  uploaderProfileImageUrl?: string | null
  canDelete?: boolean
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

  getOfficialRecordDetail: (raidId: string) =>
    apiClient.get<OfficialRecordDetail>(`/raid-records/official/${raidId}`),

  getOfficialTrashPhotos: (
    raidId: string,
    params: { trashType: TrashReportType; cursor?: string | null; size?: number },
  ) =>
    apiClient.get<RecordTrashPhotoCursorResponse>(`/raid-records/official/${raidId}/trash-photos`, {
      params: {
        trashType: params.trashType,
        cursor: params.cursor || undefined,
        size: params.size ?? 20,
      },
    }),

  getRaidPhotos: (raidId: string) =>
    apiClient
      .get<{ photos: RawChatPhotoResponse[] }>(`/chat/raids/${raidId}/photos`)
      .then((r) => ({
        ...r,
        data: {
          photos: r.data.photos.map((photo) => ({
            ...photo,
            visibility: fromApiVisibility(photo.visibility),
            uploaderNickname: photo.uploaderNickname ?? '알 수 없음',
            uploaderProfileImageUrl: photo.uploaderProfileImageUrl ?? null,
            canDelete: photo.canDelete ?? false,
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
        shareText: `${r.data.userDisplayName}님이 ${r.data.raidTitle} 플로깅 참여를 인증했어요.`,
        shareImageUrl: r.data.shareImageUrl,
        raidStats: {
          collectedCount: 0,
          participantCount: 0,
          turtlesSaved: 0,
        },
        motivationMessage: `${r.data.userDisplayName}님이 깨끗한 동네를 만들기 위해 에코 플로깅에 참여했어요.`,
        copyText: `${r.data.raidTitle} ${window.location.origin}/share/${r.data.participationId}`,
      } satisfies ShareResponse,
    })),

  getPhotoBlob: (imageUrl: string) =>
    // chat-media 응답의 imageUrl 은 /api/v1/chat/raids/.../binary 형식.
    // apiClient.baseURL = '/api/v1' 와 결합 시 이중 prefix (/api/v1/api/v1/...) 가 되어 404.
    // baseURL 과 합쳐지기 전에 prefix 제거.
    apiClient.get<Blob>(imageUrl.replace(/^\/api\/v1/, ''), { responseType: 'blob' }),

  getRaidPhotoBlob: (raidId: string, photoId: string) =>
    apiClient.get<Blob>(`/chat/raids/${raidId}/photos/${photoId}/binary`, { responseType: 'blob' }),

  deleteRaidPhoto: (raidId: string, photoId: string) =>
    apiClient.delete<void>(`/chat/raids/${raidId}/photos/${photoId}`),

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
      uploaderNickname: confirmed.uploaderNickname ?? '알 수 없음',
      uploaderProfileImageUrl: confirmed.uploaderProfileImageUrl ?? null,
      canDelete: confirmed.canDelete ?? true,
    } satisfies ChatPhotoResponse
  },
}
