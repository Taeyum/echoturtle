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

export const BADGE_LABELS: Record<string, string> = {
  FIRST_PARTICIPATION: '첫 참여',
  FIRST_VERIFICATION: '첫 인증',
  STEADY_HANDS: '꾸준한 손',
  FIELD_MASTER: '현장 달인',
  CLEANUP_EXPERT: '정리 전문가',
  FIRST_RUNNER: '첫 주자',
  POWER_OF_CONSISTENCY: '꾸준함의 힘',
  SEA_GUARDIAN: '바다 지킴이',
  HABIT_COMPLETE: '습관 완성',
  GROWTH_START: '성장 시작',
  CLEAN_WAVE: '청정 파도',
  BLUE_TIDE: '푸른 물결',
  SEA_PROTECTOR: '바다 수호자',
  LEGENDARY_TURTLE: '전설의 거북이',
  FIRST_HOST: '첫 주최',
  MEETUP_LEADER: '모임 리더',
  COMMUNITY_MAKER: '커뮤니티 메이커',
  'First Participation': '첫 참여',
  'First Verification': '첫 인증',
  'Steady Hands': '꾸준한 손',
  'Field Master': '현장 달인',
  'Cleanup Expert': '정리 전문가',
  'First Runner': '첫 주자',
  'Power Of Consistency': '꾸준함의 힘',
  'Sea Guardian': '바다 지킴이',
  'Habit Complete': '습관 완성',
  'Growth Start': '성장 시작',
  'Clean Wave': '청정 파도',
  'Blue Tide': '푸른 물결',
  'Sea Protector': '바다 수호자',
  'Legendary Turtle': '전설의 거북이',
  'First Host': '첫 주최',
  'Meetup Leader': '모임 리더',
  'Community Maker': '커뮤니티 메이커',
}

export function getBadgeLabel(value: string) {
  return BADGE_LABELS[value] ?? value
}

export function localizeBadgeText(text: string) {
  return Object.entries(BADGE_LABELS).reduce(
    (next, [code, label]) => next.replaceAll(code, label).replaceAll(code.toLowerCase(), label),
    text,
  )
}
