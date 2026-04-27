// ===== Auth =====
export interface User {
  userId: string
  nickname: string
  socialProvider?: 'kakao' | 'google'
  socialEmail?: string
  createdAt: string
  id?: string
  accountState?: 'GUEST' | 'REGISTERED'
  role?: string | null
  guestId?: string | null
  email?: string | null
  promotedAt?: string | null
  anonymizedAt?: string | null
  lastActiveAt?: string | null
}

export interface UserProfileResponse {
  id: string
  accountState: 'GUEST' | 'REGISTERED'
  role: string | null
  guestId: string | null
  email: string | null
  nickname: string | null
  promotedAt: string | null
  anonymizedAt: string | null
  lastActiveAt: string | null
  createdAt: string
}

export interface UserProfileUpdateResponse {
  id: string
  nickname: string
  updatedAt: string
}

export interface AuthTokens {
  accessToken: string
  refreshToken: string
}

export interface AuthResponse {
  userId: string
  nickname: string
  isNewUser: boolean
  accessToken: string
  refreshToken: string
  accessTokenExpiresAt: string
  refreshTokenExpiresAt: string
}

// ===== Turtle (로봇) =====
export type RobotStatus = 'collecting' | 'moving' | 'idle' | 'charging' | 'offline'

export interface TurtleRobot {
  robotCode: string
  name: string
  lat: number
  lng: number
  batteryPercent: number
  storagePercent: number
  status: RobotStatus
  updatedAt: string
}

// ===== Raid =====
export type RaidType   = 'OFFICIAL' | 'CITIZEN'
export type RaidStatus = 'SCHEDULED' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED'
export type MyRaidStatus = 'not_applied' | 'applied' | 'verified'

export interface Raid {
  raidId: string
  raidType: RaidType
  title: string
  description: string
  location: string
  lat: number
  lng: number
  status: RaidStatus
  scheduledAt: string
  startedAt: string | null
  endsAt: string | null
  targetCount: number
  participantCount: number
  collectedCount: number
  uncollectedCount: number
  hostUserId?: string
  hostNickname?: string
  emoji?: string
}

export interface RaidParticipant {
  userId: string
  raidId: string
  myStatus: MyRaidStatus
  appliedAt: string
  verifiedAt: string | null
}

export type ParticipationStatus = 'APPLIED' | 'VERIFIED' | 'CANCELLED' | 'COMPLETED'

// ===== Upload =====
export type TrashCategory = 'cigarette' | 'plastic' | 'can' | 'vinyl' | 'general'
export type ReviewStatus  = 'accepted' | 'needs_review' | 'rejected'

export interface Upload {
  uploadId: string
  userId: string
  lat: number
  lng: number
  userCategory: TrashCategory
  aiCategory: TrashCategory | null
  aiConfidence: number | null
  finalCategory: TrashCategory
  reviewStatus: ReviewStatus
  pointsEarned: number
  createdAt: string
  thumbnailUrl: string
  imageUrl: string
}

// ===== My Turtle (성장) =====
export type TurtleStage = 'egg' | 'baby' | 'adult' | 'legend'

// ===== Notification =====
export type NotificationType = 'raid_start' | 'raid_end' | 'points_earned'

export interface Notification {
  notificationId: string
  type: NotificationType
  title: string
  body: string
  linkUrl: string
  isRead: boolean
  readAt: string | null
  createdAt: string
}

export interface NotificationSettings {
  raidStart: boolean
  pointsEarned: boolean
  raidEnd: boolean
}

export interface NotificationActionResponse {
  success: boolean
}

// ===== Heatmap =====
export interface HeatmapPoint {
  lat: number
  lng: number
  weight: number
  category: TrashCategory
}

export interface HeatmapTile {
  tileId: string
  latitude: number
  longitude: number
  density: 'LOW' | 'MEDIUM' | 'HIGH'
  count: number
}

export interface HeatmapCollectionItem {
  type: 'CIGARETTE' | 'PLASTIC' | 'CAN' | 'VINYL' | 'GENERAL'
  count: number
  percent: number
}

export interface HeatmapDetailResponse {
  raidId: string
  raidTitle: string
  date: string
  summary: {
    totalCount: number
    participants: number
    tileCount: number
    uncollected: number
  }
  tiles: HeatmapTile[]
  collectionByType: HeatmapCollectionItem[]
}

export interface RecordListItem {
  raidId: string
  title: string
  location: string
  scheduledAt: string
  status: RaidStatus
  raidType: RaidType
  participantCount: number
  collectedCount: number
  uncollectedCount: number
  hostNickname?: string | null
}

export interface CitizenRecordParticipant {
  participationId: string
  raidId: string
  userId: string
  user: {
    id: string
    accountState: 'GUEST' | 'REGISTERED'
    role: string | null
    nickname: string
  }
  actorStateAtCreation: 'GUEST' | 'REGISTERED'
  status: 'APPLIED' | 'VERIFIED' | 'COMPLETED' | 'CANCELLED'
  verifiedAt: string | null
}

export interface CitizenRecordDetail {
  raidId: string
  raidType: 'CITIZEN'
  title: string
  description: string
  location: string
  lat: number
  lng: number
  status: RaidStatus
  scheduledAt: string
  participantCount: number
  hostUserId?: string
  hostNickname?: string
  participants: CitizenRecordParticipant[]
}

// ===== RaidPhoto =====
export type Visibility = 'PUBLIC' | 'PARTICIPANTS_ONLY'

export interface RaidPhoto {
  photoId: string
  raidId: string
  uploaderId: string
  uploaderNickname: string
  visibility: Visibility
  createdAt: string
  imageUrl: string
  thumbnailUrl: string
}

export interface ChatPhotoResponse {
  photoId: string
  imageUrl: string
  visibility: Visibility
  uploadedAt: string
}

// ===== Home =====
export interface HomeStatus {
  raid: {
    isActive: boolean
    currentRaid: Raid | null
    upcomingRaid: Raid | null
  }
  summary: HomeSummary
  turtles: TurtleRobot[]
  activeUserRaids: Raid[]
}

export interface HomeSummary {
  mode: 'today' | 'total'
  collectedCount: number
  participantCount: number
  uncollectedCount?: number
}

// ===== API 공통 =====
export interface PagedResponse<T> {
  items: T[]
  totalCount: number
  page: number
  size: number
  hasNext: boolean
}

export interface ApiError {
  code: string
  message: string
}

// ===== 공유 =====
export interface ShareResponse {
  participationId: string
  raidId: string
  shareTitle: string
  shareText: string
  shareImageUrl: string | null
  raidStats: {
    collectedCount: number
    participantCount: number
    turtlesSaved: number
  }
  motivationMessage: string
  copyText: string
}

// ===== QR 인증 =====
export interface VerifyResponse {
  id: string
  participationId: string
  raidId: string
  userId: string
  actorStateAtCreation: 'GUEST' | 'REGISTERED'
  status: 'VERIFIED'
  verifiedAt: string
}
