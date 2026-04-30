import type { Visibility } from '@/types'

export const VISIBILITY_LABEL: Record<Visibility, string> = {
  PUBLIC: '전체 공개',
  PARTICIPANTS_ONLY: '레이드 참여자만',
}

type ApiVisibility = 'PUBLIC' | 'RAID_ONLY'

export function toApiVisibility(visibility: Visibility): ApiVisibility {
  return visibility === 'PARTICIPANTS_ONLY' ? 'RAID_ONLY' : 'PUBLIC'
}

export function fromApiVisibility(visibility: string): Visibility {
  return visibility === 'RAID_ONLY' ? 'PARTICIPANTS_ONLY' : 'PUBLIC'
}
