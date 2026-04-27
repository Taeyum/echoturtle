import type { User } from '@/types'

export interface AuthUserResponse {
  id: string
  accountState: 'GUEST' | 'REGISTERED'
  role: string | null
  email: string | null
  guestId: string | null
  promotedAt: string | null
  nickname: string | null
}

/** 백엔드 인증/세션 응답 (raw) — Auth Service API v5 */
export interface AuthSessionResponse {
  userId: string
  user: AuthUserResponse
  profile?: { nickname: string; provider: string }
  accessToken: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  isNewUser: boolean
  signupStatus: 'PROFILE_SETUP_REQUIRED' | 'ACTIVE'
  requiredActions: string[]
  invalidateGuestSession: boolean
}

/** POST /auth/token/refresh 응답 */
export interface TokenRefreshResponse {
  accessToken: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  reuseDetected: boolean
  invalidateGuestSession: boolean
}

/** POST /auth/guest/claim 응답 */
export interface GuestClaimResponse {
  userId: string | null
  claimedGuestId: string | null
  invalidateGuestSession: boolean
}

/** 클라이언트 사용 형태 (평탄, 만료 시각 절대값 포함) */
export interface AuthSession {
  userId: string
  user: User
  accessToken: string
  refreshToken: string
  accessTokenExpiresAt: number
  isNewUser: boolean
  signupStatus: 'PROFILE_SETUP_REQUIRED' | 'ACTIVE'
  requiredActions: string[]
}
