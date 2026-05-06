import type { TurtleStage } from '@/types'

export const TURTLE_STAGES: Record<TurtleStage, { label: string; emoji: string; minLevel: number }> = {
  lv1: { label: '알', emoji: 'egg', minLevel: 1 },
  lv2: { label: '새끼 거북이', emoji: 'turtle', minLevel: 2 },
  lv3: { label: '바다 수호자', emoji: 'turtle', minLevel: 3 },
  lv4: { label: '바다 수호자', emoji: 'turtle', minLevel: 4 },
  lv5: { label: '바다의 영웅', emoji: 'turtle', minLevel: 5 },
  lv6: { label: '바다의 영웅', emoji: 'turtle', minLevel: 6 },
  lv7: { label: '전설의 거북이', emoji: 'turtle', minLevel: 7 },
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
  APPLY: 5,
  QR_VERIFY: 20,
  HOST_BONUS_BASE: 20,
  HOST_BONUS_MIN_VERIFIED: 10,
} as const

export const TRASH_CATEGORIES = [
  { value: 'all', label: '전체' },
  { value: 'cigarette', label: '담배꽁초' },
  { value: 'plastic', label: '플라스틱' },
  { value: 'can', label: '캔' },
  { value: 'vinyl', label: '비닐' },
  { value: 'general', label: '일반' },
] as const
