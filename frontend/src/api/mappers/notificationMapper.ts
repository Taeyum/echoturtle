import type {
  NotificationApiType,
  NotificationDto,
  NotificationType,
  NotificationViewModel,
  PushSubscriptionRequest,
} from '@/types/notification'
import { normalizeNotificationLink } from '@/utils/notificationLink'

const TYPE_MAP: Record<NotificationApiType, NotificationType> = {
  RAID_START_REMINDER: 'raid_start_reminder',
  RAID_START: 'raid_start',
  RAID_END: 'raid_end',
  RAID_CANCELLED: 'raid_cancelled',
  PARTICIPATION_APPROVED: 'participation_approved',
  POINTS_EARNED: 'points_earned',
}

export function toNotificationViewModel(dto: NotificationDto): NotificationViewModel {
  return {
    id: dto.notificationId,
    type: TYPE_MAP[dto.type],
    title: dto.title,
    body: dto.body,
    linkUrl: normalizeNotificationLink(dto.linkUrl),
    isRead: dto.isRead,
    readAt: dto.readAt ? new Date(dto.readAt) : null,
    createdAt: new Date(dto.createdAt),
  }
}

export function toPushSubscriptionRequest(subscription: PushSubscription): PushSubscriptionRequest {
  const json = subscription.toJSON()
  const p256dh = json.keys?.p256dh
  const auth = json.keys?.auth

  if (!json.endpoint || !p256dh || !auth) {
    throw new Error('INVALID_PUSH_SUBSCRIPTION')
  }

  return {
    endpoint: json.endpoint,
    expirationTime: json.expirationTime ?? null,
    keys: { p256dh, auth },
  }
}
