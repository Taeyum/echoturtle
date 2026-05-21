import { http, HttpResponse, passthrough } from 'msw'
import { notificationFixtures } from './notification-fixtures'

const BASE = '*/api/v1'
const MOCK_OFFICIAL_RAID_ID = '019e0150-2a42-7b3d-9202-3fa1a435bd45'
const now = '2026-05-11T09:00:00Z'

function shouldUseMock(request: Request) {
  return new URL(request.url).searchParams.get('mock') === '1'
}

const mockOfficialRecord = {
  raidId: MOCK_OFFICIAL_RAID_ID,
  type: 'OFFICIAL',
  status: 'COMPLETED',
  title: '\uad11\uc548\ub9ac \ud574\ubcc0 \ud130\ud2c0 \ud50c\ub85c\uae45',
  description:
    '\uad11\uc548\ub9ac \ud574\ubcc0\uc744 \uac78\uc73c\uba70 \uc218\uac70\ub41c \uc4f0\ub808\uae30 \uae30\ub85d\uc785\ub2c8\ub2e4.\n\uc0ac\uc9c4\uc774 \uc788\ub294 \uc6d0\uc744 \ub204\ub974\uba74 \ud604\uc7a5 \uc0ac\uc9c4\uc744 \ud655\uc778\ud560 \uc218 \uc788\uc5b4\uc694.',
  location: {
    name: '\uad11\uc548\ub9ac \ud574\uc218\uc695\uc7a5',
    lat: 35.1532,
    lng: 129.1186,
  },
  scheduledAt: now,
  startAt: '2026-05-11T09:00:00Z',
  endAt: '2026-05-11T11:00:00Z',
  summary: {
    participantCount: 18,
    collectedCount: 127,
    uncollected: {
      status: 'AVAILABLE',
      count: 9,
    },
  },
  heatmap: {
    tiles: [],
  },
  collectionByType: [
    {
      type: 'CIGARETTE',
      label: '\ub2f4\ubc30\uaf41\ucd08',
      count: 46,
      percent: 36.2,
      photoCount: 3,
      photosEndpoint: `/api/v1/raid-records/official/${MOCK_OFFICIAL_RAID_ID}/trash-photos?trashType=CIGARETTE`,
    },
    {
      type: 'PLASTIC_BOTTLE',
      label: '\ud50c\ub77c\uc2a4\ud2f1 \ubcd1',
      count: 28,
      percent: 22,
      photoCount: 2,
      photosEndpoint: `/api/v1/raid-records/official/${MOCK_OFFICIAL_RAID_ID}/trash-photos?trashType=PLASTIC_BOTTLE`,
    },
    {
      type: 'CAN',
      label: '\uce94',
      count: 21,
      percent: 16.5,
      photoCount: 1,
      photosEndpoint: `/api/v1/raid-records/official/${MOCK_OFFICIAL_RAID_ID}/trash-photos?trashType=CAN`,
    },
    {
      type: 'PLASTIC_BAG',
      label: '\ube44\ub2d0\ubd09\uc9c0',
      count: 15,
      percent: 11.8,
      photoCount: 0,
      photosEndpoint: null,
    },
    {
      type: 'PAPER',
      label: '\uc885\uc774',
      count: 10,
      percent: 7.9,
      photoCount: 0,
      photosEndpoint: null,
    },
    {
      type: 'STYROFOAM',
      label: '\uc2a4\ud2f0\ub85c\ud3fc',
      count: 7,
      percent: 5.6,
      photoCount: 0,
      photosEndpoint: null,
    },
  ],
}

function mockPhotoItems(trashType: string | null) {
  const counts: Record<string, number> = {
    CIGARETTE: 3,
    PLASTIC_BOTTLE: 2,
    CAN: 1,
  }
  const count = counts[trashType ?? ''] ?? 0

  return Array.from({ length: count }, (_, index) => ({
    photoId: `mock-${trashType?.toLowerCase() ?? 'trash'}-${index + 1}`,
    objectKey: `mock/${MOCK_OFFICIAL_RAID_ID}/${trashType}/${index + 1}.svg`,
    contentType: 'image/svg+xml',
    visibility: 'PUBLIC',
    uploadedAt: now,
  }))
}

function mockTrashTypeByClassId(classId: string | null) {
  const types: Record<string, string> = {
    '0': 'CIGARETTE',
    '4': 'PLASTIC_BOTTLE',
    '5': 'CAN',
  }
  return types[classId ?? ''] ?? null
}

function mockDetectionPhotoItems(classId: string | null) {
  const trashType = mockTrashTypeByClassId(classId)
  if (!trashType) return []
  return mockPhotoItems(trashType).map((item, index) => ({
    detectionId: `mock-detection-${classId}-${index + 1}`,
    classId: Number(classId),
    className: trashType.toLowerCase(),
    label: trashType,
    imageUrl: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(mockSvg(item.photoId))}`,
    observedAt: now,
  }))
}

function mockSvg(photoId: string) {
  const label = photoId.includes('cigarette')
    ? 'CIGARETTE'
    : photoId.includes('plastic_bottle')
      ? 'BOTTLE'
      : photoId.includes('can')
        ? 'CAN'
        : 'PHOTO'

  return `<svg xmlns="http://www.w3.org/2000/svg" width="640" height="640" viewBox="0 0 640 640">
    <defs>
      <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="#ecfeff"/>
        <stop offset="1" stop-color="#bbf7d0"/>
      </linearGradient>
    </defs>
    <rect width="640" height="640" rx="56" fill="url(#bg)"/>
    <circle cx="320" cy="300" r="142" fill="#0f172a" opacity="0.08"/>
    <circle cx="320" cy="286" r="118" fill="#ffffff" opacity="0.82"/>
    <text x="320" y="286" text-anchor="middle" font-family="Arial, sans-serif" font-size="42" font-weight="800" fill="#0f766e">${label}</text>
    <text x="320" y="346" text-anchor="middle" font-family="Arial, sans-serif" font-size="26" font-weight="700" fill="#64748b">${photoId}</text>
  </svg>`
}

export const handlers = [
  http.get(`${BASE}/raid-records/official`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()

    return HttpResponse.json({
      content: [
        {
          raidId: MOCK_OFFICIAL_RAID_ID,
          type: 'OFFICIAL',
          status: 'COMPLETED',
          title: mockOfficialRecord.title,
          description: mockOfficialRecord.description,
          locationName: mockOfficialRecord.location.name,
          locationLat: mockOfficialRecord.location.lat,
          locationLng: mockOfficialRecord.location.lng,
          capacity: 20,
          currentParticipants: mockOfficialRecord.summary.participantCount,
          scheduledAt: mockOfficialRecord.scheduledAt,
          startAt: mockOfficialRecord.startAt,
          endAt: mockOfficialRecord.endAt,
          expired: false,
          creatorId: 'mock-admin',
          creatorNickname: 'Echo Turtle',
        },
      ],
      page: {
        number: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      },
    })
  }),
  http.get(`${BASE}/raid-records/official/:raidId`, ({ request, params }) => {
    if (!shouldUseMock(request) || params.raidId !== MOCK_OFFICIAL_RAID_ID) return passthrough()
    return HttpResponse.json(mockOfficialRecord)
  }),
  http.get(`${BASE}/raids/:raidId/trash-stats/live`, ({ request, params }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json({
      raidId: params.raidId,
      totalCount: 0,
      collectionByType: [],
      updatedAt: new Date().toISOString(),
    })
  }),
  http.get(`${BASE}/raids/:raidId/trash-photos/live`, ({ request, params }) => {
    if (!shouldUseMock(request)) return passthrough()
    const url = new URL(request.url)
    const trashType = mockTrashTypeByClassId(url.searchParams.get('classId'))
    return HttpResponse.json({
      raidId: params.raidId,
      classId: Number(url.searchParams.get('classId') ?? 0),
      label: trashType,
      photos: mockDetectionPhotoItems(url.searchParams.get('classId')),
    })
  }),
  http.post(`${BASE}/sse/tickets`, async ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    const body = (await request.json()) as { raidId?: string }
    return HttpResponse.json({
      ticket: 'mock-sse-ticket',
      raidId: body.raidId,
      expiresAt: new Date(Date.now() + 10_000).toISOString(),
      ttlSeconds: 10,
    }, { status: 201 })
  }),
  http.get(`${BASE}/raid-records/official/:raidId/trash-photos`, ({ request, params }) => {
    if (!shouldUseMock(request) || params.raidId !== MOCK_OFFICIAL_RAID_ID) return passthrough()
    const url = new URL(request.url)
    const trashType = url.searchParams.get('trashType')
    return HttpResponse.json({
      raidId: params.raidId,
      trashType,
      photos: mockPhotoItems(trashType),
      nextCursor: null,
      hasNext: false,
    })
  }),
  http.get(`${BASE}/chat/raids/:raidId/photos/:photoId/binary`, ({ request, params }) => {
    if (!shouldUseMock(request) || params.raidId !== MOCK_OFFICIAL_RAID_ID) return passthrough()
    return HttpResponse.text(mockSvg(String(params.photoId)), {
      headers: {
        'Content-Type': 'image/svg+xml',
        'Cache-Control': 'no-store',
      },
    })
  }),
  http.get(`${BASE}/notifications`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    const url = new URL(request.url)
    const cursor = url.searchParams.get('cursor')
    const size = Number(url.searchParams.get('size') ?? 20)
    const filter = url.searchParams.get('filter') === 'unread' ? 'unread' : 'all'
    return HttpResponse.json(notificationFixtures.listByCursor(cursor, size, filter))
  }),
  http.get(`${BASE}/notifications/unread-count`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json({ count: notificationFixtures.unreadCount() })
  }),
  http.post(`${BASE}/notifications/:notificationId/read`, ({ request, params }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json(notificationFixtures.markRead(String(params.notificationId)))
  }),
  http.post(`${BASE}/notifications/read-all`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json(notificationFixtures.markAllRead())
  }),
  http.get(`${BASE}/users/me/notification-preferences`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json(notificationFixtures.preference())
  }),
  http.patch(`${BASE}/users/me/notification-preferences`, async ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    const patch = (await request.json()) as Record<string, boolean>
    return HttpResponse.json(notificationFixtures.applyPreferencePatch(patch))
  }),
  http.get(`${BASE}/push-subscriptions/vapid-public-key`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json({ vapidKeyId: 'vapid-2026-04', publicKey: 'BNcRdr...' })
  }),
  http.post(`${BASE}/push-subscriptions`, ({ request }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json(notificationFixtures.subscribePushOnce(), { status: 201 })
  }),
  http.delete(`${BASE}/push-subscriptions/:subscriptionId`, ({ request, params }) => {
    if (!shouldUseMock(request)) return passthrough()
    return HttpResponse.json(notificationFixtures.revokePush(String(params.subscriptionId)))
  }),
]
