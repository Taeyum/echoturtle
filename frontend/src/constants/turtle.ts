import type { TurtleStage } from '@/types'

export const TURTLE_STAGES: Record<TurtleStage, { label: string; emoji: string; minLevel: number }> = {
  egg:    { label: '알',         emoji: '🥚', minLevel: 1 },
  baby:   { label: '새끼 거북이', emoji: 'turtle', minLevel: 2 },
  adult:  { label: '바다 수호자', emoji: 'turtle', minLevel: 3 },
  legend: { label: '전설의 거북이', emoji: 'turtle', minLevel: 7 },
}

export const LEVEL_NAMES: Record<number, string> = {
  1: '알',
  2: '새끼 거북이',
  3: '바다 수호자',
  4: '바다 수호자',
  5: '바다의 영웅',
  6: '바다의 영웅',
  7: '전설의 거북이',
}

export const POINTS = {
  UPLOAD:     30,
  QR_VERIFY: 120,
} as const

export const TRASH_CATEGORIES = [
  { value: 'all',      label: '전체' },
  { value: 'cigarette', label: '담배꽁초' },
  { value: 'plastic',  label: '플라스틱' },
  { value: 'can',      label: '캔' },
  { value: 'vinyl',    label: '비닐' },
  { value: 'general',  label: '일반' },
] as const

export const BADGE_META = {
  first_upload: { emoji: '🌊', label: '첫 업로드',   description: '사진 업로드 1회' },
  raid_join:    { emoji: '🐚', label: '클린업 참여', description: '클린업 QR 인증 1회' },
  upload_10:    { emoji: '♻️', label: '10회 업로드', description: '사진 업로드 10회 누적' },
  legend:       { emoji: '🏆', label: '전설 달성',   description: '최고 레벨 도달' },
} as const
