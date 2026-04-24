// ===== Auth =====
export interface User {
  userId: string
  nickname: string
  socialProvider: 'kakao' | 'google'
  socialEmail: string
  createdAt: string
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
  id: 'mom' | 'baby'
  name: string
  lat: number
  lng: number
  batteryPercent: number
  storagePercent: number
  status: RobotStatus
  updatedAt: string
}

// ===== Raid =====
export type RaidType   = 'official' | 'user'
export type RaidStatus = 'scheduled' | 'active' | 'ended' | 'cancelled'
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

export interface MyTurtle {
  turtleId: string
  name: string
  level: number
  stageName: string
  stage: TurtleStage
  currentExp: number
  nextLevelExp: number
  totalPoints: number
  uploadCount: number
  raidCount: number
  ranking: TurtleRanking
  badges: Badge[]
}

export interface TurtleRanking {
  rank: number
  topPercent: number
  totalUsers: number
  pointsToFirst: number
  neighbors: RankingNeighbor[]
}

export interface RankingNeighbor {
  rank: number
  userId: string
  nickname: string
  profileImageUrl: string | null
  level: number
  stageName: string
  totalPoints: number
  isMe: boolean
}

export type BadgeType = 'first_upload' | 'raid_join' | 'upload_10' | 'legend'

export interface Badge {
  badgeId: string
  badgeType: BadgeType
  earned: boolean
  earnedAt: string | null
}

export interface Activity {
  activityId: string
  type: 'upload' | 'raid_verify'
  description: string
  points: number
  createdAt: string
}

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

// ===== Heatmap =====
export interface HeatmapPoint {
  lat: number
  lng: number
  weight: number
  category: TrashCategory
}

// ===== RaidPhoto =====
export type Visibility = 'public' | 'participants'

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
  raidId: string
  shareTitle: string
  shareText: string
  shareImageUrl: string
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
  raidId: string
  raidType: RaidType
  myStatus: MyRaidStatus
  verifiedAt: string
  pointsEarned: number
  totalPoints: number
  isGuest: boolean
  message: string
}
