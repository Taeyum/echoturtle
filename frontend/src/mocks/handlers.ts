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

export const handlers = [
  // ===== Auth =====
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

  http.delete(`${BASE}/auth/sessions/current`, () =>
    new HttpResponse(null, { status: 204 }),
  ),

  http.post(`${BASE}/auth/guest/claim`, () =>
    HttpResponse.json({
      userId: 'mock-user-uuid-001',
      claimedGuestId: null,
      invalidateGuestSession: true,
    }),
  ),

  // ===== Home =====
  http.get(`${BASE}/home/active`, ({ request }) => {
    const url = new URL(request.url)
    const mode = url.searchParams.get('mode')
    return HttpResponse.json(mode === 'idle' ? mockHomeIdleResponse : mockHomeActiveResponse)
  }),

  // ===== 거북이 클린업 =====
  // 백엔드 표준 페이지 envelope (content/page) 로 응답
  http.get(`${BASE}/raids/official`, ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    if (status === 'COMPLETED') {
      const ended = [
        { ...mockCurrentRaid, raidId: 'r1', title: '충장로 봄맞이 클린데이', location: '광주 동구 충장로', status: 'COMPLETED', collectedCount: 247, emoji: '🌿', scheduledAt: '2025-04-09T10:00:00+09:00' },
        { ...mockCurrentRaid, raidId: 'r2', title: '동구 해안 클린업', location: '광주 동구 해안로', status: 'COMPLETED', collectedCount: 183, emoji: '💧', scheduledAt: '2025-03-22T10:00:00+09:00' },
        { ...mockCurrentRaid, raidId: 'r3', title: '북구 생태하천 정화 활동', location: '광주 북구 생태하천', status: 'COMPLETED', collectedCount: 312, emoji: '🌾', scheduledAt: '2025-03-08T10:00:00+09:00' },
        { ...mockCurrentRaid, raidId: 'r4', title: '1차 충장로 클린데이', location: '광주 동구 충장로', status: 'COMPLETED', collectedCount: 198, emoji: '🌊', scheduledAt: '2025-02-15T10:00:00+09:00' },
        { ...mockCurrentRaid, raidId: 'r5', title: '서구 극락강 정화', location: '광주 서구 극락강', status: 'COMPLETED', collectedCount: 156, emoji: '🐠', scheduledAt: '2025-02-01T10:00:00+09:00' },
      ]
      return HttpResponse.json({ content: ended, page: { number: 0, size: 50, totalElements: ended.length, totalPages: 1 } })
    }
    const items = [mockCurrentRaid, mockUpcomingRaid]
    return HttpResponse.json({ content: items, page: { number: 0, size: 10, totalElements: items.length, totalPages: 1 } })
  }),

  http.get(`${BASE}/raids/current`, () =>
    HttpResponse.json(mockCurrentRaid),
  ),

  http.get(`${BASE}/raids/:raidId`, ({ params }) =>
    HttpResponse.json({ ...mockCurrentRaid, raidId: params.raidId }),
  ),

  http.get(`${BASE}/raids/:raidId/heatmap`, ({ request }) => {
    const url = new URL(request.url)
    const category = url.searchParams.get('category') ?? 'all'
    const ALL_POINTS = [
      { lat: 35.1531, lng: 129.1185, weight: 9, category: 'cigarette' },
      { lat: 35.1533, lng: 129.1187, weight: 7, category: 'cigarette' },
      { lat: 35.1529, lng: 129.1183, weight: 6, category: 'cigarette' },
      { lat: 35.1540, lng: 129.1192, weight: 8, category: 'plastic' },
      { lat: 35.1542, lng: 129.1195, weight: 5, category: 'plastic' },
      { lat: 35.1538, lng: 129.1189, weight: 6, category: 'plastic' },
      { lat: 35.1527, lng: 129.1178, weight: 7, category: 'can' },
      { lat: 35.1525, lng: 129.1175, weight: 4, category: 'can' },
      { lat: 35.1535, lng: 129.1200, weight: 3, category: 'vinyl' },
      { lat: 35.1537, lng: 129.1202, weight: 2, category: 'vinyl' },
      { lat: 35.1522, lng: 129.1172, weight: 5, category: 'general' },
      { lat: 35.1545, lng: 129.1198, weight: 4, category: 'general' },
      { lat: 35.1518, lng: 129.1168, weight: 3, category: 'cigarette' },
      { lat: 35.1550, lng: 129.1205, weight: 6, category: 'plastic' },
      { lat: 35.1520, lng: 129.1190, weight: 2, category: 'vinyl' },
    ]
    const points = category === 'all'
      ? ALL_POINTS
      : ALL_POINTS.filter((p) => p.category === category)
    return HttpResponse.json(points)
  }),

  http.get(`${BASE}/raids/:raidId/me`, () =>
    HttpResponse.json({ userId: 'user-001', raidId: 'raid-001', myStatus: 'applied', appliedAt: new Date().toISOString(), verifiedAt: null }),
  ),

  http.post(`${BASE}/raids/:raidId/apply`, () =>
    HttpResponse.json({ success: true }),
  ),

  http.delete(`${BASE}/raids/:raidId/apply`, () =>
    HttpResponse.json({ success: true }),
  ),

  http.post(`${BASE}/raids/:raidId/verify`, ({ params }) =>
    HttpResponse.json({
      raidId: params.raidId,
      raidType: 'OFFICIAL',
      myStatus: 'verified',
      verifiedAt: new Date().toISOString(),
      pointsEarned: 120,
      totalPoints: 680,
      isGuest: false,
      message: '환경 지킴 캠페인에 동참해주셔서 감사해요!',
    }),
  ),

  http.get(`${BASE}/raids/:raidId/photos`, () =>
    HttpResponse.json({ items: [], totalCount: 0, page: 1, size: 20, hasNext: false }),
  ),

  http.post(`${BASE}/raids/:raidId/share`, ({ params }) =>
    HttpResponse.json({
      raidId: params.raidId,
      shareTitle: '오늘 EchoTurtle 클린업에 참여했어요! 🐢',
      shareText: '환경 지킴 캠페인에 동참했어요. 함께 바다를 지켜요!',
      shareImageUrl: '',
      raidStats: { collectedCount: 247, participantCount: 62, turtlesSaved: 247 },
      motivationMessage: '오늘 거북이가 바다거북 247마리를 지켰어요 🐢',
      copyText: `오늘 EchoTurtle 클린업에 참여했어요! 🐢 ${window?.location?.origin ?? 'https://www.echoturtle.kr'}/share/${params.raidId}`,
    }),
  ),

  // ===== 시민 클린업 =====
  http.get(`${BASE}/raids/citizen`, () => {
    const userRaids = [
      { ...mockCurrentRaid, raidId: 'ur1', raidType: 'CITIZEN', title: '서구 극락강 쓰담쓰담', location: '광주 서구 극락강', status: 'COMPLETED', participantCount: 15, hostNickname: '바다수호자99', emoji: '🌊', scheduledAt: '2025-04-09T09:00:00+09:00', description: '극락강 주변을 깨끗하게 만들어봐요! 장갑과 집게는 준비되어 있습니다.' },
      { ...mockCurrentRaid, raidId: 'ur2', raidType: 'CITIZEN', title: '광산구 황룡강 새벽 청소', location: '광주 광산구 황룡강', status: 'COMPLETED', participantCount: 9, hostNickname: '환경지킴이', emoji: '🌅', scheduledAt: '2025-03-28T06:00:00+09:00', description: '이른 아침 황룡강을 함께 정화해요.' },
      { ...mockCurrentRaid, raidId: 'ur3', raidType: 'CITIZEN', title: '남구 영산강 플로깅', location: '광주 남구 영산강', status: 'COMPLETED', participantCount: 22, hostNickname: '초록바다123', emoji: '🏃', scheduledAt: '2025-03-15T10:00:00+09:00', description: '달리면서 쓰레기도 줍고 건강도 챙겨요!' },
      { ...mockCurrentRaid, raidId: 'ur4', raidType: 'CITIZEN', title: '동구 천변 봄 청소', location: '광주 동구 천변', status: 'COMPLETED', participantCount: 11, hostNickname: '초록바다123', emoji: '🌸', scheduledAt: '2025-02-22T10:00:00+09:00', description: '봄맞이 천변 대청소!' },
    ]
    return HttpResponse.json({ content: userRaids, page: { number: 0, size: 50, totalElements: userRaids.length, totalPages: 1 } })
  }),

  http.post(`${BASE}/user-raids`, async ({ request }) => {
    const body = await request.json() as Record<string, unknown>
    return HttpResponse.json({ ...mockCurrentRaid, raidType: 'CITIZEN', ...body, raidId: `user-raid-${Date.now()}` }, { status: 201 })
  }),

  http.get(`${BASE}/user-raids/:raidId`, ({ params }) =>
    HttpResponse.json({
      ...mockCurrentRaid, raidId: params.raidId, raidType: 'CITIZEN', title: '서구 극락강 쓰담쓰담',
      location: '광주 서구 극락강', status: 'COMPLETED', participantCount: 15,
      hostNickname: '바다수호자99', emoji: '🌊', scheduledAt: '2025-04-09T09:00:00+09:00',
      description: '극락강 주변을 깨끗하게 만들어봐요! 장갑과 집게는 준비되어 있습니다. 누구나 참여 가능해요!',
    }),
  ),

  http.get(`${BASE}/user-raids/:raidId/photos`, () =>
    HttpResponse.json({ items: [], totalCount: 0, page: 1, size: 20, hasNext: false }),
  ),

  http.post(`${BASE}/user-raids/:raidId/photos`, () =>
    HttpResponse.json({
      photoId: `photo-${Date.now()}`,
      raidId: 'ur1',
      uploaderId: 'user-001',
      uploaderNickname: '테스트유저',
      visibility: 'PUBLIC',
      createdAt: new Date().toISOString(),
      imageUrl: 'https://placehold.co/400x400/0F6E56/white?text=🐢',
      thumbnailUrl: 'https://placehold.co/200x200/0F6E56/white?text=🐢',
    }, { status: 201 }),
  ),

  http.post(`${BASE}/raids/:raidId/photos`, () =>
    HttpResponse.json({
      photoId: `photo-${Date.now()}`,
      raidId: 'raid-001',
      uploaderId: 'user-001',
      uploaderNickname: '테스트유저',
      visibility: 'PUBLIC',
      createdAt: new Date().toISOString(),
      imageUrl: 'https://placehold.co/400x400/0F6E56/white?text=🐢',
      thumbnailUrl: 'https://placehold.co/200x200/0F6E56/white?text=🐢',
    }, { status: 201 }),
  ),

  http.post(`${BASE}/user-raids/:raidId/apply`, () =>
    HttpResponse.json({ success: true }),
  ),

  http.post(`${BASE}/user-raids/:raidId/verify`, ({ params }) =>
    HttpResponse.json({
      raidId: params.raidId,
      raidType: 'CITIZEN',
      myStatus: 'verified',
      verifiedAt: new Date().toISOString(),
      pointsEarned: 120,
      totalPoints: 680,
      isGuest: false,
      message: '환경 지킴 캠페인에 동참해주셔서 감사해요!',
    }),
  ),

  // ===== 내 클린업 =====
  http.get(`${BASE}/raids/me`, () => {
    const myRaids = [
      { ...mockCurrentRaid, raidId: 'my1', title: '충장로 봄맞이 클린데이', location: '광주 동구 충장로', status: 'ACTIVE', raidType: 'OFFICIAL', participantCount: 62, targetCount: 100 },
      { ...mockCurrentRaid, raidId: 'my2', title: '남구 영산강 플로깅', location: '광주 남구 영산강', status: 'SCHEDULED', raidType: 'CITIZEN', participantCount: 8, targetCount: 20, scheduledAt: new Date(Date.now() + 86400000 * 3).toISOString() },
      { ...mockCurrentRaid, raidId: 'my3', title: '서구 극락강 쓰담쓰담', location: '광주 서구 극락강', status: 'COMPLETED', raidType: 'CITIZEN', emoji: '🌊', scheduledAt: '2025-04-09T10:00:00+09:00' },
      { ...mockCurrentRaid, raidId: 'my4', title: '1차 충장로 클린데이', location: '광주 동구 충장로', status: 'COMPLETED', raidType: 'OFFICIAL', scheduledAt: '2025-04-02T14:00:00+09:00' },
    ]
    return HttpResponse.json({ content: myRaids, page: { number: 0, size: 10, totalElements: myRaids.length, totalPages: 1 } })
  }),

  // ===== 내 거북이 =====
  http.get(`${BASE}/turtles/me`, () =>
    HttpResponse.json(mockTurtleStats),
  ),

  http.get(`${BASE}/turtles/me/activities`, () =>
    HttpResponse.json(mockTurtleActivities),
  ),

  http.get(`${BASE}/turtles/me/badges`, () =>
    HttpResponse.json(mockTurtleBadges),
  ),

  // ===== 사용자 =====
  http.get(`${BASE}/users/me`, () =>
    HttpResponse.json({ userId: 'user-001', nickname: '테스트유저', socialProvider: 'kakao', socialEmail: 'test@kakao.com', createdAt: new Date().toISOString() }),
  ),

  http.patch(`${BASE}/users/me/nickname`, async ({ request }) => {
    const body = await request.json() as { nickname: string }
    return HttpResponse.json({ userId: 'user-001', nickname: body.nickname })
  }),

  http.patch(`${BASE}/users/me/notifications`, () =>
    HttpResponse.json({ success: true }),
  ),

  http.delete(`${BASE}/users/me`, () =>
    HttpResponse.json({ success: true }),
  ),

  // ===== 알림 =====
  http.get(`${BASE}/notifications/unread-count`, () =>
    HttpResponse.json({ count: 0 }),
  ),

  http.get(`${BASE}/notifications`, () =>
    HttpResponse.json({
      items: [
        { notificationId: 'n1', type: 'raid_start', title: '클린업 시작!', body: '광안리 해변 대청소가 시작됐어요', linkUrl: '/raid/raid-001', isRead: false, readAt: null, createdAt: new Date(Date.now() - 1800000).toISOString() },
        { notificationId: 'n2', type: 'points_earned', title: '+120 포인트!', body: 'QR 인증으로 120포인트를 얻었어요', linkUrl: '/turtle', isRead: true, readAt: new Date().toISOString(), createdAt: new Date(Date.now() - 3600000).toISOString() },
      ],
      totalCount: 2, page: 1, size: 20, hasNext: false,
    }),
  ),

  http.patch(`${BASE}/notifications/:notificationId/read`, () =>
    HttpResponse.json({ success: true }),
  ),

  http.post(`${BASE}/notifications/read-all`, () =>
    HttpResponse.json({ success: true }),
  ),

  // ===== Push subscription =====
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



