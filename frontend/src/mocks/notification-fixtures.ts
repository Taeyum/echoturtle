import type {
  NotificationDto,
  NotificationListResponse,
  NotificationPreferencePatchRequest,
  NotificationPreferenceResponse,
  PushSubscriptionResponse,
} from '@/types/notification'

const PAGE_SIZE = 20

const seedNotifications: NotificationDto[] = [
  {
    notificationId: 'notif-001',
    type: 'POINTS_EARNED',
    title: '포인트가 적립되었어요',
    body: '오늘 활동으로 120포인트를 획득했어요.',
    linkUrl: '/turtle',
    isRead: false,
    readAt: null,
    createdAt: '2026-04-29T09:40:00Z',
  },
  {
    notificationId: 'notif-002',
    type: 'RAID_END',
    title: '에코 플로깅이 종료되었어요',
    body: '참여한 에코 플로깅이 종료되어 결과를 확인할 수 있어요.',
    linkUrl: '/raid',
    isRead: false,
    readAt: null,
    createdAt: '2026-04-29T08:10:00Z',
  },
  {
    notificationId: 'notif-003',
    type: 'RAID_START',
    title: '터틀 플로깅이 곧 시작돼요',
    body: '예정된 터틀 플로깅 시작 시간이 다가오고 있어요.',
    linkUrl: '/raid',
    isRead: true,
    readAt: '2026-04-28T10:05:00Z',
    createdAt: '2026-04-28T09:55:00Z',
  },
]

const notifications = [...seedNotifications]
let preference: NotificationPreferenceResponse = {
  raidStartEnabled: true,
  raidCancelledEnabled: true,
  participationApprovedEnabled: true,
  pointsEarnedEnabled: true,
  raidEndEnabled: false,
  webPushEnabled: false,
  updatedAt: '2026-04-29T09:40:00Z',
}
let pushSequence = 1

function toCursor(index: number) {
  return `cursor-${index}`
}

function fromCursor(cursor: string | null) {
  if (!cursor) return 0
  const parsed = Number(cursor.replace('cursor-', ''))
  return Number.isNaN(parsed) ? 0 : parsed
}

export const notificationFixtures = {
  listByCursor(cursor: string | null, size = PAGE_SIZE, filter: 'all' | 'unread' = 'all'): NotificationListResponse {
    const filtered = filter === 'unread' ? notifications.filter((item) => !item.isRead) : notifications
    const start = fromCursor(cursor)
    const items = filtered.slice(start, start + size)
    const nextIndex = start + items.length
    return {
      items,
      nextCursor: nextIndex < filtered.length ? toCursor(nextIndex) : null,
      hasMore: nextIndex < filtered.length,
    }
  },

  unreadCount() {
    return notifications.filter((item) => !item.isRead).length
  },

  markRead(notificationId: string) {
    const target = notifications.find((item) => item.notificationId === notificationId)
    if (!target) return { notificationId, alreadyRead: false }
    const alreadyRead = target.isRead
    if (!alreadyRead) {
      target.isRead = true
      target.readAt = new Date().toISOString()
    }
    return { notificationId, alreadyRead }
  },

  markAllRead() {
    const unread = notifications.filter((item) => !item.isRead)
    unread.forEach((item) => {
      item.isRead = true
      item.readAt = new Date().toISOString()
    })
    return { updated: unread.length }
  },

  preference() {
    return preference
  },

  applyPreferencePatch(patch: NotificationPreferencePatchRequest) {
    preference = {
      ...preference,
      ...patch,
      updatedAt: new Date().toISOString(),
    }
    return preference
  },

  subscribePushOnce(): PushSubscriptionResponse {
    preference = {
      ...preference,
      webPushEnabled: true,
      updatedAt: new Date().toISOString(),
    }
    return {
      subscriptionId: `push-sub-${pushSequence++}`,
      message: 'Push subscription saved.',
    }
  },

  revokePush(subscriptionId: string) {
    preference = {
      ...preference,
      webPushEnabled: false,
      updatedAt: new Date().toISOString(),
    }
    return {
      pushSubscriptionId: subscriptionId,
      status: 'REVOKED' as const,
      revokedReason: 'USER_DISABLED' as const,
    }
  },
}
