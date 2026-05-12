import type {
  CitizenRecordDetail,
  Raid,
  RaidStatus,
  RaidType,
  VerifyResponse,
} from '@/types'
import type { ParticipationResponse } from '@/types/participation'
import type { HomeActiveResponse } from '@/types/home'

export interface RawRaidResponse {
  raidId: string
  type?: RaidType
  raidType?: RaidType
  status: RaidStatus
  title: string
  description?: string
  locationName?: string
  locationLat?: number
  locationLng?: number
  capacity?: number
  currentParticipants?: number
  scheduledAt: string
  startAt?: string
  endAt?: string
  cancelledAt?: string
  expired?: boolean
  creatorId?: string
  creatorNickname?: string | null
  participants?: Array<{
    participationId: string
    raidId: string
    userId: string
    user: {
      id: string
      accountState: 'GUEST' | 'REGISTERED'
      role: string | null
      nickname: string
    }
    actorStateAtCreation: 'GUEST' | 'REGISTERED'
    status: 'APPLIED' | 'VERIFIED' | 'COMPLETED' | 'CANCELLED'
    verifiedAt: string | null
  }>
}

function toSafeNumber(value: number | null | undefined) {
  return typeof value === 'number' ? value : 0
}

export function toRaid(raw: RawRaidResponse): Raid {
  return {
    raidId: raw.raidId,
    raidType: raw.type ?? raw.raidType ?? 'CITIZEN',
    title: raw.title,
    description: raw.description ?? '',
    location: raw.locationName ?? '',
    lat: raw.locationLat ?? 0,
    lng: raw.locationLng ?? 0,
    status: raw.status,
    scheduledAt: raw.scheduledAt,
    startedAt: raw.startAt ?? null,
    endsAt: raw.endAt ?? null,
    targetCount: toSafeNumber(raw.capacity),
    participantCount: toSafeNumber(raw.currentParticipants),
    collectedCount: 0,
    uncollectedCount: 0,
    expired: raw.expired ?? false,
    hostUserId: raw.creatorId ?? undefined,
    hostNickname: raw.creatorNickname ?? undefined,
  }
}

export function toCitizenRecordDetail(raw: RawRaidResponse): CitizenRecordDetail {
  return {
    raidId: raw.raidId,
    raidType: 'CITIZEN',
    title: raw.title,
    description: raw.description ?? '',
    location: raw.locationName ?? '',
    lat: raw.locationLat ?? 0,
    lng: raw.locationLng ?? 0,
    status: raw.status,
    scheduledAt: raw.scheduledAt,
    endsAt: raw.endAt ?? null,
    participantCount: toSafeNumber(raw.currentParticipants),
    expired: raw.expired ?? false,
    hostUserId: raw.creatorId ?? undefined,
    hostNickname: raw.creatorNickname ?? undefined,
    participants: raw.participants ?? [],
  }
}

export function toCurrentRaid(raw: HomeActiveResponse['activeRaid']): Raid | null {
  if (!raw) return null

  return {
    raidId: raw.raidId,
    raidType: raw.type as RaidType,
    title: raw.title,
    description: '',
    location: raw.location.name ?? '',
    lat: raw.location.lat ?? 0,
    lng: raw.location.lng ?? 0,
    status: 'ACTIVE',
    scheduledAt: raw.startAt,
    startedAt: raw.startAt,
    endsAt: raw.endAt,
    targetCount: toSafeNumber(raw.capacity),
    participantCount: toSafeNumber(raw.verifiedParticipants),
    collectedCount: 0,
    uncollectedCount: 0,
    // HomeActiveResponse 는 활성 raid 만 반환하므로 server SoT 상 expired=false
    expired: false,
  }
}

export function toVerifyResponse(participation: ParticipationResponse): VerifyResponse {
  return {
    id: participation.id,
    participationId: participation.id,
    raidId: participation.raidId,
    userId: participation.userId,
    actorStateAtCreation: participation.actorStateAtCreation,
    status: 'VERIFIED',
    verifiedAt: participation.verifiedAt ?? new Date().toISOString(),
  }
}
