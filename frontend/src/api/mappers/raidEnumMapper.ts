import type { RaidType, RaidStatus } from '@/types'

export const RAID_TYPE_LABEL: Record<RaidType, string> = {
  OFFICIAL: '터틀 플로깅',
  CITIZEN: '에코 플로깅',
}

export const RAID_STATUS_LABEL: Record<RaidStatus, string> = {
  SCHEDULED: '예정',
  ACTIVE: '진행중',
  COMPLETED: '완료',
  CANCELLED: '취소됨',
}
