import type { AuthSession, AuthSessionResponse } from '@/types/auth'

export function toAuthSession(res: AuthSessionResponse): AuthSession {
  const nickname = res.user?.nickname ?? res.profile?.nickname ?? ''
  return {
    userId: res.userId,
    user: {
      // BE 가 socialProvider 를 응답으로 노출하면 정정
      userId: String(res.userId),
      nickname,
      socialProvider: 'google',
      socialEmail: res.user?.email ?? '',
      createdAt: new Date().toISOString(),
    },
    accessToken: res.accessToken,
    refreshToken: res.refreshToken,
    accessTokenExpiresAt: Date.now() + res.expiresIn * 1000,
    isNewUser: res.isNewUser,
    signupStatus: res.signupStatus,
    requiredActions: res.requiredActions ?? [],
  }
}
