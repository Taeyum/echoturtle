import { http, HttpResponse } from 'msw'
import {
  mockCurrentRaid,
  mockHomeActiveResponse,
  mockHomeIdleResponse,
  mockTurtleActivities,
  mockTurtleBadges,
  mockTurtleStats,
  mockUpcomingRaid,
} from './data'
import type { ParticipationResponse } from '@/types/participation'

const BASE = '/api/v1'

const mockAuthUser = (provider: 'KAKAO' | 'GOOGLE', email: string) => ({
  userId: 'mock-user-uuid-001',
  user: {
    id: 'mock-user-uuid-001',
    accountState: 'REGISTERED',
    role: 'USER',
    email,
    guestId: null,
    promotedAt: '2026-04-27T10:00:00Z',
    nickname: '테스트유저',
  },
  profile: { nickname: '테스트유저', provider },
  accessToken: 'mock-access-token',
  refreshToken: 'mock-refresh-token',
  tokenType: 'Bearer',
  expiresIn: 3600,
  isNewUser: false,
  signupStatus: 'ACTIVE',
  requiredActions: [],
  invalidateGuestSession: false,
})

const officialRaid = mockCurrentRaid
const citizenRaid = {
  ...mockCurrentRaid,
  raidId: 'citizen-raid-001',
  raidType: 'CITIZEN' as const,
  title: '서구 극락강 쓰담쓰담',
  location: '광주 서구 극락강',
  hostUserId: 'host-001',
  hostNickname: '바다수호자99',
  description: '극락강 주변을 함께 정화해요.',
  participantCount: 15,
  targetCount: 20,
}

let participations: ParticipationResponse[] = [
  {
    id: 'part-001',
    raidId: officialRaid.raidId,
    userId: 'mock-user-uuid-001',
    user: {
      id: 'mock-user-uuid-001',
      accountState: 'REGISTERED' as const,
      role: 'USER',
      nickname: '테스트유저',
    },
    actorStateAtCreation: 'REGISTERED' as const,
    status: 'APPLIED' as const,
    appliedAt: new Date(Date.now() - 1000 * 60 * 15).toISOString(),
    verifiedAt: null,
    completedAt: null,
    cancelledAt: null,
  },
]

let chatMessages = [
  {
    messageId: 'msg-001',
    raidId: officialRaid.raidId,
    senderId: 'host-001',
    senderNickname: '바다수호자99',
    content: '방금 도착했어요!',
    sentAt: new Date(Date.now() - 1000 * 60 * 20).toISOString(),
  },
]

const chatPhotos = [
  {
    photoId: 'photo-001',
    imageUrl: '/mock/photo-001.jpg',
    visibility: 'PUBLIC' as const,
    uploadedAt: new Date(Date.now() - 1000 * 60 * 10).toISOString(),
    thumbnailUrl: '/mock/photo-001.jpg',
  },
]

function pageResponse<T>(content: T[]) {
  return {
    content,
    page: {
      number: 0,
      size: content.length || 20,
      totalElements: content.length,
      totalPages: 1,
    },
  }
}

export const handlers = [
  http.post(`${BASE}/auth/oauth/kakao/callback`, () =>
    HttpResponse.json(mockAuthUser('KAKAO', 'test@kakao.com')),
  ),
  http.post(`${BASE}/auth/oauth/google/callback`, () =>
    HttpResponse.json(mockAuthUser('GOOGLE', 'test@gmail.com')),
  ),
  http.post(`${BASE}/auth/token/refresh`, () =>
    HttpResponse.json({
      accessToken: 'mock-new-access-token',
      refreshToken: 'mock-new-refresh-token',
      tokenType: 'Bearer',
      expiresIn: 3600,
      reuseDetected: false,
      invalidateGuestSession: false,
    }),
  ),
  http.delete(`${BASE}/auth/sessions/current`, () => new HttpResponse(null, { status: 204 })),
  http.post(`${BASE}/auth/guest/claim`, () =>
    HttpResponse.json({
      userId: 'mock-user-uuid-001',
      claimedGuestId: null,
      invalidateGuestSession: true,
    }),
  ),

  http.get(`${BASE}/home/active`, ({ request }) => {
    const url = new URL(request.url)
    const mode = url.searchParams.get('mode')
    return HttpResponse.json(mode === 'idle' ? mockHomeIdleResponse : mockHomeActiveResponse)
  }),

  http.get(`${BASE}/raids/official`, ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    if (status === 'COMPLETED') {
      return HttpResponse.json(pageResponse([
        { ...officialRaid, raidId: 'official-ended-001', title: '충장로 봄맞이 클린데이', status: 'COMPLETED' as const, scheduledAt: '2025-04-09T10:00:00+09:00' },
      ]))
    }
    return HttpResponse.json(pageResponse([officialRaid, mockUpcomingRaid]))
  }),

  http.get(`${BASE}/raids/citizen`, () =>
    HttpResponse.json(pageResponse([
      citizenRaid,
      { ...citizenRaid, raidId: 'citizen-raid-002', title: '남구 영산강 플로깅', participantCount: 22, targetCount: 30 },
    ])),
  ),

  http.get(`${BASE}/raids/me`, () =>
    HttpResponse.json(pageResponse([
      { ...officialRaid, myStatus: { userId: 'mock-user-uuid-001', raidId: officialRaid.raidId, myStatus: 'verified', appliedAt: new Date().toISOString(), verifiedAt: new Date().toISOString() } },
      { ...citizenRaid, status: 'SCHEDULED' as const, myStatus: { userId: 'mock-user-uuid-001', raidId: citizenRaid.raidId, myStatus: 'applied', appliedAt: new Date().toISOString(), verifiedAt: null } },
    ])),
  ),

  http.get(`${BASE}/raids/:raidId`, ({ params }) => {
    const raidId = String(params.raidId)
    if (raidId.startsWith('citizen')) return HttpResponse.json({ ...citizenRaid, raidId })
    return HttpResponse.json({ ...officialRaid, raidId })
  }),

  http.post(`${BASE}/raids`, async ({ request }) => {
    const body = await request.json() as Record<string, unknown>
    return HttpResponse.json(
      {
        ...citizenRaid,
        ...body,
        raidId: `citizen-${Date.now()}`,
        raidType: 'CITIZEN',
      },
      { status: 201 },
    )
  }),

  http.get(`${BASE}/raids/:raidId/heatmap`, () =>
    HttpResponse.json([
      { lat: 35.1531, lng: 129.1185, weight: 9, category: 'cigarette' },
      { lat: 35.1540, lng: 129.1192, weight: 8, category: 'plastic' },
      { lat: 35.1527, lng: 129.1178, weight: 7, category: 'can' },
    ]),
  ),

  http.post(`${BASE}/raids/:raidId/participations`, ({ params }) => {
    const participation = {
      id: `part-${Date.now()}`,
      raidId: String(params.raidId),
      userId: 'mock-user-uuid-001',
      user: {
        id: 'mock-user-uuid-001',
        accountState: 'REGISTERED' as const,
        role: 'USER',
        nickname: '테스트유저',
      },
      actorStateAtCreation: 'REGISTERED' as const,
      status: 'APPLIED' as const,
      appliedAt: new Date().toISOString(),
      verifiedAt: null,
      completedAt: null,
      cancelledAt: null,
    }
    participations = [participation, ...participations.filter((item) => item.raidId !== participation.raidId)]
    return HttpResponse.json(participation, { status: 201 })
  }),

  http.delete(`${BASE}/participations/:participationId`, ({ params }) => {
    participations = participations.filter((item) => item.id !== String(params.participationId))
    return new HttpResponse(null, { status: 204 })
  }),

  http.patch(`${BASE}/participations/:participationId/verify`, ({ params }) => {
    const participation = participations.find((item) => item.id === String(params.participationId))
    if (!participation) {
      return HttpResponse.json({ code: 'ENG_006', detail: '참여 정보를 찾을 수 없어요.', status: 404 }, { status: 404 })
    }

    const verifiedAt = new Date().toISOString()
    const verifiedParticipation: ParticipationResponse = {
      ...participation,
      status: 'VERIFIED',
      verifiedAt,
    }
    participations = participations.map((item) =>
      item.id === verifiedParticipation.id ? verifiedParticipation : item,
    )

    return HttpResponse.json({
      id: `verify-${Date.now()}`,
      participationId: verifiedParticipation.id,
      raidId: verifiedParticipation.raidId,
      userId: verifiedParticipation.userId,
      actorStateAtCreation: verifiedParticipation.actorStateAtCreation,
      status: 'VERIFIED',
      verifiedAt,
    })
  }),

  http.get(`${BASE}/participations/:participationId`, ({ params }) => {
    const participation = participations.find((item) => item.id === String(params.participationId))
    if (!participation) {
      return HttpResponse.json({ code: 'ENG_006', detail: '참여 정보를 찾을 수 없어요.', status: 404 }, { status: 404 })
    }
    return HttpResponse.json(participation)
  }),

  http.get(`${BASE}/participations/:participationId/share-card`, ({ params }) =>
    HttpResponse.json({
      participationId: String(params.participationId),
      shareTitle: '오늘 EchoTurtle 클린업에 참여했어요! 🐢',
      shareText: '환경 지킴 캠페인에 동참했어요.',
      shareImageUrl: '',
    }),
  ),

  http.get(`${BASE}/users/me/participations`, () => {
    const history = participations.map((item) => ({
      ...item,
      raid: {
        raidId: item.raidId,
        title: item.raidId.startsWith('citizen') ? citizenRaid.title : officialRaid.title,
        status: item.cancelledAt ? 'CANCELLED' : 'COMPLETED',
        type: item.raidId.startsWith('citizen') ? 'CITIZEN' : 'OFFICIAL',
      },
      earnedPoints: item.actorStateAtCreation === 'REGISTERED' ? 50 : null,
      description: item.actorStateAtCreation === 'REGISTERED' ? '회원 상태로 참여했으므로 보상이 지급돼요.' : '게스트 참여라 보상이 없어요.',
    }))
    return HttpResponse.json(pageResponse(history))
  }),

  http.get(`${BASE}/chat/raids/:raidId/messages`, ({ params }) =>
    HttpResponse.json({
      raidId: String(params.raidId),
      messages: chatMessages.filter((item) => item.raidId === String(params.raidId)),
      nextCursor: null,
      hasMore: false,
    }),
  ),

  http.post(`${BASE}/chat/raids/:raidId/messages`, async ({ params, request }) => {
    const body = await request.json() as { content: string }
    const message = {
      messageId: `msg-${Date.now()}`,
      raidId: String(params.raidId),
      senderId: 'mock-user-uuid-001',
      senderNickname: '테스트유저',
      content: body.content,
      sentAt: new Date().toISOString(),
    }
    chatMessages = [...chatMessages, message]
    return HttpResponse.json(message, { status: 201 })
  }),

  http.post(`${BASE}/chat/raids/:raidId/photos/presigned`, async ({ params, request }) => {
    const body = await request.json() as { contentType: string; visibility: string }
    const photoId = `photo-${Date.now()}`
    return HttpResponse.json({
      photoId,
      objectKey: `photos/${String(params.raidId)}/${photoId}.${body.contentType.split('/')[1] ?? 'jpg'}`,
      uploadUrl: `https://mock-storage.local/${photoId}`,
      expiresIn: 600,
      visibility: body.visibility,
    }, { status: 201 })
  }),

  http.post(`${BASE}/chat/raids/:raidId/photos/:photoId/confirm`, ({ params }) => {
    const photo = {
      photoId: String(params.photoId),
      imageUrl: `/api/v1/chat/raids/${String(params.raidId)}/photos/${String(params.photoId)}/binary`,
      visibility: 'PUBLIC' as const,
      uploadedAt: new Date().toISOString(),
    }
    return HttpResponse.json(photo)
  }),

  http.get(`${BASE}/chat/raids/:raidId/photos`, () =>
    HttpResponse.json({
      photos: chatPhotos.map((photo) => ({
        photoId: photo.photoId,
        imageUrl: photo.imageUrl,
        visibility: photo.visibility,
        uploadedAt: photo.uploadedAt,
        thumbnailUrl: photo.thumbnailUrl,
      })),
    }),
  ),

  http.get(`${BASE}/turtles/me`, () => HttpResponse.json(mockTurtleStats)),
  http.get(`${BASE}/turtles/me/activities`, () => HttpResponse.json(mockTurtleActivities)),
  http.get(`${BASE}/turtles/me/badges`, () => HttpResponse.json(mockTurtleBadges)),

  http.get(`${BASE}/users/me`, () =>
    HttpResponse.json({
      userId: 'user-001',
      nickname: '테스트유저',
      socialProvider: 'kakao',
      socialEmail: 'test@kakao.com',
      createdAt: new Date().toISOString(),
      notificationSettings: {
        raidStart: true,
        pointsEarned: true,
        raidEnd: false,
      },
    }),
  ),
  http.patch(`${BASE}/users/me/nickname`, async ({ request }) => {
    const body = await request.json() as { nickname: string }
    return HttpResponse.json({ userId: 'user-001', nickname: body.nickname })
  }),
  http.patch(`${BASE}/users/me/notifications`, () => HttpResponse.json({ success: true })),
  http.delete(`${BASE}/users/me`, () => HttpResponse.json({ success: true })),

  http.get(`${BASE}/notifications/unread-count`, () => HttpResponse.json({ count: 0 })),
  http.get(`${BASE}/notifications`, () =>
    HttpResponse.json({
      items: [
        {
          notificationId: 'n1',
          type: 'raid_start',
          title: '클린업 시작!',
          body: '광안리 해변 대청소가 시작됐어요',
          linkUrl: '/raid/raid-001',
          isRead: false,
          readAt: null,
          createdAt: new Date(Date.now() - 1800000).toISOString(),
        },
      ],
      totalCount: 1,
      page: 1,
      size: 20,
      hasNext: false,
    }),
  ),
  http.patch(`${BASE}/notifications/:notificationId/read`, () => HttpResponse.json({ success: true })),
  http.post(`${BASE}/notifications/read-all`, () => HttpResponse.json({ success: true })),

  http.post(`${BASE}/push/subscriptions`, () =>
    HttpResponse.json({
      subscriptionId: `push-sub-${Date.now()}`,
      message: '푸시 알림 구독이 등록됐어요.',
    }),
  ),
  http.delete(`${BASE}/push/subscriptions/:subscriptionId`, () =>
    HttpResponse.json({ message: '푸시 알림 구독이 해제됐어요.' }),
  ),
]
