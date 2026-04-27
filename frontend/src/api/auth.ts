import { apiClient } from './client'
import { getOrCreateDeviceId } from '@/utils/deviceId'
import type { AuthSessionResponse, TokenRefreshResponse, GuestClaimResponse } from '@/types/auth'

interface OAuthCallbackBody {
  authorizationCode: string
  redirectUri: string
  deviceId: string
}

interface LogoutBody {
  refreshToken: string
}

function buildOAuthBody(authorizationCode: string, redirectUri: string): OAuthCallbackBody {
  return {
    authorizationCode,
    redirectUri,
    deviceId: getOrCreateDeviceId(),
  }
}

export const authApi = {
  googleCallback: (authorizationCode: string, redirectUri: string) =>
    apiClient.post<AuthSessionResponse>(
      '/auth/oauth/google/callback',
      buildOAuthBody(authorizationCode, redirectUri),
    ),

  kakaoCallback: (authorizationCode: string, redirectUri: string) =>
    apiClient.post<AuthSessionResponse>(
      '/auth/oauth/kakao/callback',
      buildOAuthBody(authorizationCode, redirectUri),
    ),

  refresh: (refreshToken: string) =>
    apiClient.post<TokenRefreshResponse>('/auth/token/refresh', { refreshToken }),

  logout: (refreshToken: string) =>
    apiClient.delete<void>('/auth/sessions/current', {
      data: { refreshToken } as LogoutBody,
    }),

  guestClaim: () =>
    apiClient.post<GuestClaimResponse>('/auth/guest/claim'),
}
