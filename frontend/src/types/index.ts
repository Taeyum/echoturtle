// ===== Auth =====
export type UserRole = 'USER' | 'ADMIN' | 'SUPER_ADMIN'

export interface User {
  userId: string
  nickname: string
  profileImage?: string | null
  socialProvider?: 'kakao' | 'google'
  socialEmail?: string
  createdAt: string
  id?: string
  accountState?: 'GUEST' | 'REGISTERED'
  role?: UserRole | null
  guestId?: string | null
  email?: string | null
  promotedAt?: string | null
  anonymizedAt?: string | null
  lastActiveAt?: string | null
}

export interface UserProfileResponse {
  id: string
  accountState: 'GUEST' | 'REGISTERED'
  role?: UserRole
  guestId?: string
  email?: string
  nickname?: string
  profileImageUrl?: string | null
  promotedAt?: string
  anonymizedAt?: string
  lastActiveAt?: string
  createdAt: string
}

export interface UserProfileUpdateResponse {
  id: string
  nickname: string
  profileImageUrl?: string | null
  updatedAt: string
}

export interface NicknameCheckResponse {
  available: boolean
}

export interface AdminUserSearchResponse {
  id: string
  email: string
  currentRole: UserRole
  availableRoles: UserRole[]
}

export interface AdminUserRoleChangeResponse {
  id: string
  email: string
  previousRole: UserRole
  newRole: UserRole
  refreshTokenRevocationRequested: boolean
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
  expired: boolean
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

export interface HostQrSession {
  raidId: string
  status: RaidStatus | null
  qrToken: string | null
  hostQrUrl: string | null
  issuedAt: string | null
  expiresAt: string | null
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
export type TurtleStage = 'lv1' | 'lv2' | 'lv3' | 'lv4' | 'lv5' | 'lv6' | 'lv7'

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
    uncollected: number | null
  }
  tiles: HeatmapTile[]
  collectionByType: HeatmapCollectionItem[]
}

export type TrashReportType =
  | 'CIGARETTE'
  | 'BOTTLE_CAP'
  | 'PLASTIC_BAG'
  | 'PAPER'
  | 'PLASTIC_BOTTLE'
  | 'CAN'
  | 'PLASTIC_CONTAINER'
  | 'STYROFOAM'
  | 'GLASS_BOTTLE'

export interface RaidLiveTrashTypeCount {
  classId: number
  className: string
  label: string
  count: number
}

export interface RaidLiveTrashStats {
  raidId: string
  totalCount: number
  collectionByType: RaidLiveTrashTypeCount[]
  updatedAt: string
}

export interface RaidLiveTrashPhotoResponse {
  raidId: string
  classId: number
  label: string
  photos: Array<{
    detectionId: string
    classId: number
    className: string
    label: string
    imageUrl: string
    observedAt: string
  }>
}

export interface OfficialRecordDetail {
  raidId: string
  type: 'OFFICIAL'
  status: 'COMPLETED'
  title: string
  description: string | null
  location: {
    name: string
    lat: number
    lng: number
  } | null
  scheduledAt: string
  startAt: string | null
  endAt: string | null
  summary: {
    participantCount: number
    collectedCount: number
    uncollected: {
      status: 'NOT_AVAILABLE' | 'AVAILABLE' | string
      count: number | null
    }
  }
  heatmap?: {
    tiles: HeatmapTile[]
  }
  collectionByType: Array<{
    type: TrashReportType
    label: string
    count: number
    percent: number
    photoCount: number
    photosEndpoint: string | null
  }>
}

export interface RecordTrashPhotoCursorResponse {
  raidId: string
  trashType: TrashReportType
  photos: Array<{
    photoId: string
    imageUrl: string
    thumbnailUrl: string | null
    objectKey: string
    contentType: string
    visibility: 'PUBLIC' | 'RAID_ONLY'
    uploadedAt: string
  }>
  nextCursor: string | null
  hasNext: boolean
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
  hostUserId?: string | null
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
  endsAt: string | null
  participantCount: number
  expired: boolean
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
  uploaderNickname: string
  uploaderProfileImageUrl?: string | null
  canDelete: boolean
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
  officialCollectedCount?: number
  officialParticipantCount?: number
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
