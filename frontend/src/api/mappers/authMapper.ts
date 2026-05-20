import type { AuthSession, AuthSessionResponse } from '@/types/auth'

export function toAuthSession(res: AuthSessionResponse): AuthSession {
  // OAuth provider 표시 이름(res.profile.nickname)을 nickname 자리에 박지 않는다.
  // backend AuthSessionResponse.user 가 nickname 의 유일한 source 이며, 미설정이면 빈 문자열로
  // 두어 PROFILE_SETUP_REQUIRED 흐름에서 신규 입력을 받게 한다.
  const nickname = res.user?.nickname ?? ''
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
