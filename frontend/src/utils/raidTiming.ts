import type { Raid } from '@/types'

const MINUTE_MS = 60 * 1000
const HOUR_MS = 60 * MINUTE_MS

export const CANCEL_CUTOFF_HOURS = 3
export const HOST_START_WINDOW_MINUTES = 30
export const CHAT_GRACE_HOURS = 6

function toTime(value: string | null | undefined) {
  return value ? new Date(value).getTime() : null
}

function formatDurationMs(ms: number) {
  const totalMinutes = Math.max(0, Math.floor(ms / MINUTE_MS))
  const hours = Math.floor(totalMinutes / 60)
  const minutes = totalMinutes % 60

  if (hours > 0) return `${hours}시간 ${minutes}분`
  return `${minutes}분`
}

export function getStartDiffMs(scheduledAt: string, now = Date.now()) {
  return new Date(scheduledAt).getTime() - now
}

export function isRaidExpired(raid: Raid, now = Date.now()) {
  if (raid.expired === true && raid.status !== 'COMPLETED' && raid.status !== 'CANCELLED') {
    return true
  }

  const endTime = toTime(raid.endsAt)
  return endTime !== null
    && now >= endTime
    && raid.status !== 'COMPLETED'
    && raid.status !== 'CANCELLED'
}

export function isRaidDelayed(raid: Raid, now = Date.now()) {
  return raid.status === 'SCHEDULED' && getStartDiffMs(raid.scheduledAt, now) < 0 && !isRaidExpired(raid, now)
}

export function canHostStartRaid(raid: Raid, now = Date.now()) {
  const diff = getStartDiffMs(raid.scheduledAt, now)
  return raid.status === 'SCHEDULED' && diff <= HOST_START_WINDOW_MINUTES * MINUTE_MS && !isRaidExpired(raid, now)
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
