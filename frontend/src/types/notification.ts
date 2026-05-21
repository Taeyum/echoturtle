export type NotificationApiType =
  | 'RAID_START_REMINDER'
  | 'RAID_START'
  | 'RAID_END'
  | 'RAID_CANCELLED'
  | 'PARTICIPATION_APPROVED'
  | 'POINTS_EARNED'

export interface NotificationDto {
  notificationId: string
  type: NotificationApiType
  title: string
  body: string
  linkUrl: string | null
  isRead: boolean
  readAt: string | null
  createdAt: string
}

export interface NotificationListResponse {
  items: NotificationDto[]
  nextCursor: string | null
  hasMore: boolean
}

export interface UnreadCountResponse {
  count: number
}

export interface MarkReadResponse {
  notificationId: string
  alreadyRead: boolean
}

export interface ReadAllResponse {
  updated: number
}

export interface NotificationPreferenceResponse {
  raidStartEnabled: boolean
  raidCancelledEnabled: boolean
  participationApprovedEnabled: boolean
  pointsEarnedEnabled: boolean
  raidEndEnabled: boolean
  webPushEnabled: boolean
  updatedAt: string
}

export type NotificationPreferencePatchRequest = Partial<{
  raidStartEnabled: boolean
  raidCancelledEnabled: boolean
  participationApprovedEnabled: boolean
  pointsEarnedEnabled: boolean
  raidEndEnabled: boolean
  webPushEnabled: boolean
}>

export interface PushSubscriptionRequest {
  endpoint: string
  expirationTime: number | null
  keys: {
    p256dh: string
    auth: string
  }
}

export interface PushSubscriptionResponse {
  subscriptionId: string
  message: string
}

export type NotificationType =
  | 'raid_start_reminder'
  | 'raid_start'
  | 'raid_end'
  | 'raid_cancelled'
  | 'participation_approved'
  | 'points_earned'

export interface NotificationViewModel {
  id: string
  type: NotificationType
  title: string
  body: string
  linkUrl: string | null
  isRead: boolean
  readAt: Date | null
  createdAt: Date
}
