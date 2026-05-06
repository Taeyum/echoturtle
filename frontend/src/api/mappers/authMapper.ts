import type { AuthSession, AuthSessionResponse } from '@/types/auth'

export function toAuthSession(res: AuthSessionResponse): AuthSession {
  const nickname = res.user?.nickname ?? res.profile?.nickname ?? ''
  // profile.provider는 대문자('KAKAO'|'GOOGLE')로 내려오므로 소문자로 정규화
  const provider = (res.profile?.provider ?? '').toLowerCase() as 'kakao' | 'google'

  return {
    userId: res.userId,
    user: {
      userId: res.userId,
      nickname,
      profileImage: res.user?.profileImageUrl ?? null,
      socialProvider: provider || 'google',
      socialEmail: res.user?.email ?? '',
      createdAt: new Date().toISOString(),
    },
    accessToken: res.accessToken,
    accessTokenExpiresAt: Date.now() + res.expiresIn * 1000,
    isNewUser: res.isNewUser,
    signupStatus: res.signupStatus,
    requiredActions: res.requiredActions ?? [],
  }
}
