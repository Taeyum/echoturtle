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

const tempSsafyRecordIds = new Set<string>()

const TEMP_SSAFY_COLLECTION_BY_TYPE: OfficialRecordDetail['collectionByType'] = [
  {
    type: 'CIGARETTE',
    label: '\ub2f4\ubc30\uaf41\ucd08',
    count: 7,
    percent: 38.9,
    photoCount: 2,
    photosEndpoint: 'temp-ssafy-trash-photos',
  },
  {
    type: 'PLASTIC_BOTTLE',
    label: '\ud50c\ub77c\uc2a4\ud2f1 \ubcd1',
    count: 5,
    percent: 27.8,
    photoCount: 2,
    photosEndpoint: 'temp-ssafy-trash-photos',
  },
  {
    type: 'CAN',
    label: '\uce94',
    count: 3,
    percent: 16.7,
    photoCount: 1,
    photosEndpoint: 'temp-ssafy-trash-photos',
  },
  {
    type: 'PAPER',
    label: '\uc885\uc774',
    count: 2,
    percent: 11.1,
    photoCount: 1,
    photosEndpoint: 'temp-ssafy-trash-photos',
  },
  {
    type: 'PLASTIC_BAG',
    label: '\ube44\ub2d0\ubd09\uc9c0',
    count: 1,
    percent: 5.5,
    photoCount: 1,
    photosEndpoint: 'temp-ssafy-trash-photos',
  },
]

function applyTemporarySsafyTrashData(record: OfficialRecordDetail): OfficialRecordDetail {
  if (!record.title.toLowerCase().includes('ssafy') || record.collectionByType.length > 0) {
    return record
  }

  const collectedCount = TEMP_SSAFY_COLLECTION_BY_TYPE.reduce((sum, item) => sum + item.count, 0)
  tempSsafyRecordIds.add(record.raidId)

  return {
    ...record,
    summary: {
      ...record.summary,
      collectedCount: record.summary.collectedCount || collectedCount,
    },
    collectionByType: TEMP_SSAFY_COLLECTION_BY_TYPE,
  }
}

function buildTemporaryTrashPhotos(
  raidId: string,
  trashType: TrashReportType,
): RecordTrashPhotoCursorResponse {
  const photoCount = TEMP_SSAFY_COLLECTION_BY_TYPE.find((item) => item.type === trashType)?.photoCount ?? 1

  return {
    raidId,
    trashType,
    photos: Array.from({ length: Math.max(1, photoCount) }, (_, index) => ({
      photoId: `temp-ssafy-${trashType.toLowerCase()}-${index + 1}`,
      objectKey: `temp/ssafy/${trashType.toLowerCase()}/${index + 1}.svg`,
      contentType: 'image/svg+xml',
      visibility: 'PUBLIC',
      uploadedAt: new Date().toISOString(),
    })),
    nextCursor: null,
    hasNext: false,
  }
}

function buildTemporaryTrashPhotoBlob(photoId: string) {
  const label = photoId
    .replace(/^temp-ssafy-/, '')
    .replace(/-\d+$/, '')
    .replace(/-/g, ' ')
    .toUpperCase()
  const palette = photoId.includes('plastic')
    ? ['#38bdf8', '#0f766e']
    : photoId.includes('can')
      ? ['#34d399', '#047857']
      : photoId.includes('paper')
        ? ['#fbbf24', '#92400e']
        : photoId.includes('bag')
          ? ['#5eead4', '#0f766e']
          : ['#fb7185', '#9f1239']
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="720" height="720" viewBox="0 0 720 720">
    <defs>
      <linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="${palette[0]}"/>
        <stop offset="1" stop-color="${palette[1]}"/>
      </linearGradient>
    </defs>
    <rect width="720" height="720" rx="72" fill="url(#g)"/>
    <circle cx="560" cy="150" r="92" fill="rgba(255,255,255,0.24)"/>
    <circle cx="154" cy="548" r="118" fill="rgba(255,255,255,0.16)"/>
    <text x="360" y="332" text-anchor="middle" font-family="Arial, sans-serif" font-size="44" font-weight="800" fill="#fff">SSAFY</text>
    <text x="360" y="398" text-anchor="middle" font-family="Arial, sans-serif" font-size="38" font-weight="800" fill="#fff">${label}</text>
    <text x="360" y="468" text-anchor="middle" font-family="Arial, sans-serif" font-size="26" font-weight="700" fill="rgba(255,255,255,0.78)">temporary photo</text>
  </svg>`

  return new Blob([svg], { type: 'image/svg+xml' })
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
    apiClient
      .get<OfficialRecordDetail>(`/raid-records/official/${raidId}`)
      .then((r) => ({ ...r, data: applyTemporarySsafyTrashData(r.data) })),

  getOfficialTrashPhotos: (
    raidId: string,
    params: { trashType: TrashReportType; cursor?: string | null; size?: number },
  ) => {
    if (tempSsafyRecordIds.has(raidId)) {
      return Promise.resolve({
        data: buildTemporaryTrashPhotos(raidId, params.trashType),
      } as { data: RecordTrashPhotoCursorResponse })
    }

    return apiClient.get<RecordTrashPhotoCursorResponse>(`/raid-records/official/${raidId}/trash-photos`, {
      params: {
        trashType: params.trashType,
        cursor: params.cursor || undefined,
        size: params.size ?? 20,
      },
    })
  },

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
    apiClient.get<Blob>(imageUrl, { responseType: 'blob' }),

  getRaidPhotoBlob: (raidId: string, photoId: string) => {
    if (photoId.startsWith('temp-ssafy-')) {
      return Promise.resolve({ data: buildTemporaryTrashPhotoBlob(photoId) } as { data: Blob })
    }

    return apiClient.get<Blob>(`/chat/raids/${raidId}/photos/${photoId}/binary`, { responseType: 'blob' })
  },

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
