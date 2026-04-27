import type { ParticipationStatus } from '@/types'

export const PARTICIPATION_STATUS_LABEL: Record<ParticipationStatus, string> = {
  APPLIED: '신청 완료',
  VERIFIED: 'QR 인증 완료',
  CANCELLED: '취소됨',
  COMPLETED: '레이드 완료',
}
