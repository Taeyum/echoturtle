import type { Raid, HomeStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'
import type {
  TurtleActivityCursorResponse,
  TurtleBadgeResponse,
  TurtleStatsResponse,
} from '@/types/turtle'

export const mockCurrentRaid: Raid = {
  raidId: 'raid-001',
  raidType: 'OFFICIAL',
  title: '광안리 해변 대청소',
  description: '거북이와 함께 광안리 해변을 깨끗하게!',
  location: '부산 광안리 해수욕장',
  lat: 35.1531,
  lng: 129.1185,
  status: 'ACTIVE',
  scheduledAt: new Date(Date.now() - 1000 * 60 * 60).toISOString(),
  startedAt:   new Date(Date.now() - 1000 * 60 * 60).toISOString(),
  endsAt:      new Date(Date.now() + 1000 * 60 * 60 * 2).toISOString(),
  targetCount: 50,
  participantCount: 32,
  collectedCount: 247,
  uncollectedCount: 8,
  emoji: '🏖️',
}

export const mockUpcomingRaid: Raid = {
  raidId: 'raid-002',
  raidType: 'OFFICIAL',
  title: '해운대 클린 클린업',
  description: '해운대 해변 플라스틱 집중 수거',
  location: '부산 해운대 해수욕장',
  lat: 35.1588,
  lng: 129.1603,
  status: 'SCHEDULED',
  scheduledAt: new Date(Date.now() + 1000 * 60 * 60 * 24 * 3).toISOString(),
  startedAt: null,
  endsAt: null,
  targetCount: 100,
  participantCount: 45,
  collectedCount: 0,
  uncollectedCount: 0,
  emoji: '🌊',
}

export const mockHomeStatusActive: HomeStatus = {
  raid: {
    isActive: true,
    currentRaid: mockCurrentRaid,
    upcomingRaid: null,
  },
  summary: {
    mode: 'today',
    collectedCount: 247,
    participantCount: 32,
    uncollectedCount: 8,
  },
  turtles: [
    {
      robotCode: 'rt-001',
      name: '엄마 거북이',
      lat: 35.1531,
      lng: 129.1185,
      batteryPercent: 78,
      storagePercent: 45,
      status: 'collecting',
      updatedAt: new Date().toISOString(),
    },
    {
      robotCode: 'rt-002',
      name: '아기 거북이',
      lat: 35.1540,
      lng: 129.1190,
      batteryPercent: 92,
      storagePercent: 30,
      status: 'moving',
      updatedAt: new Date().toISOString(),
    },
  ],
  activeUserRaids: [],
}

export const mockHomeStatusIdle: HomeStatus = {
  raid: {
    isActive: false,
    currentRaid: null,
    upcomingRaid: mockUpcomingRaid,
  },
  summary: {
    mode: 'total',
    collectedCount: 12480,
    participantCount: 1024,
  },
  turtles: [],
  activeUserRaids: [
    {
      raidId: 'user-raid-001',
      raidType: 'CITIZEN',
      title: '서구 극락강 쓰담쓰담',
      description: '극락강변을 깨끗하게!',
      location: '광주 서구 극락강변',
      lat: 35.1500,
      lng: 126.8500,
      status: 'ACTIVE',
      scheduledAt: new Date(Date.now() - 3600000).toISOString(),
      startedAt: new Date(Date.now() - 3600000).toISOString(),
      endsAt: new Date(Date.now() + 3600000).toISOString(),
      targetCount: 20,
      participantCount: 15,
      collectedCount: 42,
      uncollectedCount: 3,
      hostNickname: '바다수호자99',
      emoji: '🌿',
    },
    {
      raidId: 'user-raid-002',
      raidType: 'CITIZEN',
      title: '북구 문화공원 정화',
      description: '문화공원 주변 정화활동',
      location: '광주 북구 문화공원',
      lat: 35.1700,
      lng: 126.9100,
      status: 'ACTIVE',
      scheduledAt: new Date(Date.now() - 1800000).toISOString(),
      startedAt: new Date(Date.now() - 1800000).toISOString(),
      endsAt: new Date(Date.now() + 5400000).toISOString(),
      targetCount: 15,
      participantCount: 9,
      collectedCount: 18,
      uncollectedCount: 1,
      hostNickname: '환경지킴이',
      emoji: '🏞️',
    },
    {
      raidId: 'user-raid-003',
      raidType: 'CITIZEN',
      title: '송정해변 플로깅',
      description: '해변가 플로깅 모임',
      location: '부산 해운대 송정해변',
      lat: 35.1780,
      lng: 129.2000,
      status: 'ACTIVE',
      scheduledAt: new Date(Date.now() - 2400000).toISOString(),
      startedAt: new Date(Date.now() - 2400000).toISOString(),
      endsAt: new Date(Date.now() + 4200000).toISOString(),
      targetCount: 30,
      participantCount: 22,
      collectedCount: 67,
      uncollectedCount: 5,
      hostNickname: '에코러너',
      emoji: '🏖️',
    },
  ],
}

/** 기본으로 active 상태 내보내기 (호환용) */
export const mockHomeStatus = mockHomeStatusActive

/** BE Home Service API v1 응답 형태 (GET /api/v1/home/active) */
export const mockHomeActiveResponse: HomeActiveResponse = {
  hasActiveRaid: true,
  todayStats: {
    totalCollected: 247,
    totalParticipants: 32,
  },
  activeRaid: {
    raidId: 'raid-001',
    type: 'OFFICIAL',
    title: '광안리 해변 대청소',
    location: { name: '부산 광안리 해수욕장', lat: 35.1531, lng: 129.1185 },
    capacity: 50,
    verifiedParticipants: 32,
    startAt: new Date(Date.now() - 1000 * 60 * 60).toISOString(),
    endAt: new Date(Date.now() + 1000 * 60 * 60 * 2).toISOString(),
  },
  robots: [
    {
      robotCode: 'rt-001',
      name: '엄마 거북이',
      location: { name: null, lat: 35.1531, lng: 129.1185 },
    },
    {
      robotCode: 'rt-002',
      name: '아기 거북이',
      location: { name: null, lat: 35.154, lng: 129.119 },
    },
  ],
  mottoMessage: '오늘 거북이가 바다거북 247마리를 지켰어요 🐢',
}

export const mockHomeIdleResponse: HomeActiveResponse = {
  hasActiveRaid: false,
  todayStats: {
    totalCollected: 12480,
    totalParticipants: 1024,
  },
  activeRaid: null,
  robots: [],
  mottoMessage: '지금까지 거북이가 바다거북 12,480마리를 지켰어요 🐢',
}

export const mockTurtleStats: TurtleStatsResponse = {
  userId: 'user-001',
  level: 3,
  exp: 350,
  expToNextLevel: 250,
  totalPickups: 12,
  totalPoints: 1230,
}

export const mockTurtleActivities: TurtleActivityCursorResponse = {
  activities: [
    {
      logId: 'a1',
      activityType: 'RAID_COMPLETED',
      refId: 'raid-001',
      earnedPoints: 120,
      description: '광안리 해변 대청소 참여 인증',
      occurredAt: new Date(Date.now() - 3600000).toISOString(),
    },
    {
      logId: 'a2',
      activityType: 'BADGE_AWARDED',
      refId: 'badge-bronze',
      earnedPoints: 0,
      description: '뱃지 수여: BRONZE',
      occurredAt: new Date(Date.now() - 7200000).toISOString(),
    },
  ],
  nextCursor: null,
  hasNext: false,
}

export const mockTurtleBadges: TurtleBadgeResponse[] = [
  {
    id: 'badge-bronze',
    code: 'BRONZE',
    title: '브론즈',
    description: '100포인트 이상 달성',
    iconUrl: null,
    pointThreshold: 100,
    owned: true,
    awardedAt: new Date(Date.now() - 86400000 * 5).toISOString(),
  },
  {
    id: 'badge-silver',
    code: 'SILVER',
    title: '실버',
    description: '500포인트 이상 달성',
    iconUrl: null,
    pointThreshold: 500,
    owned: true,
    awardedAt: new Date(Date.now() - 86400000 * 2).toISOString(),
  },
  {
    id: 'badge-gold',
    code: 'GOLD',
    title: '골드',
    description: '1,000포인트 이상 달성',
    iconUrl: null,
    pointThreshold: 1000,
    owned: true,
    awardedAt: new Date(Date.now() - 86400000).toISOString(),
  },
  {
    id: 'badge-platinum',
    code: 'PLATINUM',
    title: '플래티넘',
    description: '5,000포인트 이상 달성',
    iconUrl: null,
    pointThreshold: 5000,
    owned: false,
    awardedAt: null,
  },
]
