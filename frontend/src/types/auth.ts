import type { User } from '@/types'

/** 백엔드 인증/세션 응답 (raw) */
export interface AuthSessionResponse {
  userId: number
  user: { id: number; nickname: string; email: string }
  profile?: { nickname: string; profileImageUrl?: string }
  accessToken: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  isNewUser: boolean
  signupStatus: 'PENDING' | 'COMPLETED'
  requiredActions: string[]
  invalidateGuestSession: boolean
}

/** 클라이언트 사용 형태 (평탄, 만료 시각 절대값 포함) */
export interface AuthSession {
  userId: number
  user: User
  accessToken: string
  refreshToken: string
  accessTokenExpiresAt: number
  isNewUser: boolean
  signupStatus: 'PENDING' | 'COMPLETED'
  requiredActions: string[]
}
