import type { Raid } from '@/types'

const MINUTE_MS = 60 * 1000
const HOUR_MS = 60 * MINUTE_MS

export const CANCEL_CUTOFF_HOURS = 3
export const HOST_START_WINDOW_MINUTES = 30
export const CHAT_GRACE_HOURS = 6

function formatDurationMs(ms: number) {
  const totalMinutes = Math.max(0, Math.floor(ms / MINUTE_MS))
  const hours = Math.floor(totalMinutes / 60)
  const minutes = totalMinutes % 60

  if (hours > 0) return `${hours}시간 ${minutes}분`
  return `${minutes}분`
}

function toTime(value?: string | null) {
  if (!value) return null

  const time = new Date(value).getTime()
  return Number.isNaN(time) ? null : time
}

export function getStartDiffMs(scheduledAt: string, now = Date.now()) {
  return new Date(scheduledAt).getTime() - now
}

// server SoT — raid.expired 는 backend Raid.isExpiredAt() 결과 (endAt < now && status != COMPLETED && status != CANCELLED).
// ACTIVE 라도 endAt 경과 시 expired=true 가 올 수 있다 (COMPLETED transition 직전 윈도우). UI 는 만료로 표시한다.
// COMPLETED / CANCELLED 는 만료 표시에서 제외한다 (이미 종료 상태).
export function isRaidExpired(raid: Raid) {
  if (raid.status === 'COMPLETED' || raid.status === 'CANCELLED') return false
  return raid.expired === true
}

export function isRaidDelayed(raid: Raid, now = Date.now()) {
  return raid.status === 'SCHEDULED' && getStartDiffMs(raid.scheduledAt, now) < 0 && !isRaidExpired(raid)
}

export function canHostStartRaid(raid: Raid, now = Date.now()) {
  const diff = getStartDiffMs(raid.scheduledAt, now)
  return raid.status === 'SCHEDULED' && diff <= HOST_START_WINDOW_MINUTES * MINUTE_MS && !isRaidExpired(raid)
}

export function canCancelBeforeStart(raid: Raid, now = Date.now()) {
  return raid.status === 'SCHEDULED' && getStartDiffMs(raid.scheduledAt, now) > CANCEL_CUTOFF_HOURS * HOUR_MS
}

export function isRaidChatClosed(raid: Raid, now = Date.now()) {
  if (raid.status === 'SCHEDULED' || raid.status === 'ACTIVE') {
    return false
  }

  if (raid.status === 'COMPLETED') {
    const endTime = toTime(raid.endsAt)
    if (endTime === null) return true
    return now > endTime + CHAT_GRACE_HOURS * HOUR_MS
  }

  return true
}

export function getStartCountdownLabel(scheduledAt: string, now = Date.now()) {
  const diff = getStartDiffMs(scheduledAt, now)
  if (diff >= 0) {
    return formatDurationMs(diff)
  }
  return `${formatDurationMs(Math.abs(diff))} 지남`
}
