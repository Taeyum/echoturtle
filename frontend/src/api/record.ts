import { apiClient } from './client'
import { toPagedResponse, type PageResponse } from './mappers/pageMapper'
import type {
  ChatPhotoResponse,
  CitizenRecordDetail,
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

export const recordApi = {
  getOfficialRecords: (params?: { page?: number; size?: number }): Promise<PagedResponse<RecordListItem>> =>
    apiClient
      .get<PageResponse<RecordListItem>>('/raid-records/official', { params })
      .then((r) => toPagedResponse(r.data)),

  getCitizenRecords: (params?: { page?: number; size?: number }): Promise<PagedResponse<RecordListItem>> =>
    apiClient
      .get<PageResponse<RecordListItem>>('/raid-records/citizen', { params })
      .then((r) => toPagedResponse(r.data)),

  getCitizenRecordDetail: (raidId: string) =>
    apiClient.get<CitizenRecordDetail>(`/raid-records/citizen/${raidId}`),

  getOfficialHeatmap: (raidId: string, params?: { trashType?: string }) =>
    apiClient.get<HeatmapDetailResponse>(`/heatmaps/${raidId}`, { params }),

  getRaidPhotos: (raidId: string) =>
    apiClient.get<{ photos: ChatPhotoResponse[] }>(`/chat/raids/${raidId}/photos`),

  getShareCard: (participationId: string) =>
    apiClient.get<ShareResponse>(`/participations/${participationId}/share-card`),

  getPhotoBlob: (imageUrl: string) =>
    apiClient.get<Blob>(imageUrl, { responseType: 'blob' }),

  uploadRaidPhoto: async (raidId: string, file: File, visibility: Visibility) => {
    const { data: presigned } = await apiClient.post<ChatPhotoPresignedResponse>(
      `/chat/raids/${raidId}/photos/presigned`,
      {
        contentType: file.type || 'application/octet-stream',
        visibility,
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

    const { data: confirmed } = await apiClient.post<ChatPhotoResponse>(
      `/chat/raids/${raidId}/photos/${presigned.photoId}/confirm`,
      { objectKey: presigned.objectKey },
    )

    return confirmed
  },
}
