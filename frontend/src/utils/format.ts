/** 날짜 포맷: "5월 10일 (토) 14:00" */
export function formatDateTime(iso: string): string {
  const d = new Date(iso)
  const month = d.getMonth() + 1
  const date  = d.getDate()
  const days  = ['일', '월', '화', '수', '목', '금', '토']
  const day   = days[d.getDay()]
  const hour  = String(d.getHours()).padStart(2, '0')
  const min   = String(d.getMinutes()).padStart(2, '0')
  return `${month}월 ${date}일 (${day}) ${hour}:${min}`
}

function startOfLocalDay(date: Date): Date {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate())
}

export function getCalendarDayDiff(iso: string): number {
  const now = startOfLocalDay(new Date())
  const target = startOfLocalDay(new Date(iso))
  return Math.round((target.getTime() - now.getTime()) / (1000 * 60 * 60 * 24))
}

export function isTodayDate(iso: string): boolean {
  return getCalendarDayDiff(iso) === 0
}

export function toLocalDateTimeInputValue(iso: string): string {
  const date = new Date(iso)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hour = String(date.getHours()).padStart(2, '0')
  const minute = String(date.getMinutes()).padStart(2, '0')
  return `${year}-${month}-${day}T${hour}:${minute}`
}

export function fromLocalDateTimeInputValue(value: string): string {
  return new Date(value).toISOString()
}

/** D-day 계산: "D-3" | "D-day" | "일정 지남" */
export function getDday(iso: string): string {
  const diff = getCalendarDayDiff(iso)
  if (diff < 0) return '일정 지남'
  if (diff === 0) return 'D-day'
  return `D-${diff}`
}

/** 숫자 3자리 콤마: 1234 → "1,234" */
export function formatCount(n: number): string {
  return n.toLocaleString('ko-KR')
}

/** 상대 시간: "3분 전", "2시간 전" */
export function timeAgo(iso: string): string {
  const diff = Date.now() - new Date(iso).getTime()
  const mins  = Math.floor(diff / 60000)
  if (mins < 1)   return '방금 전'
  if (mins < 60)  return `${mins}분 전`
  const hours = Math.floor(mins / 60)
  if (hours < 24) return `${hours}시간 전`
  const days  = Math.floor(hours / 24)
  return `${days}일 전`
}
