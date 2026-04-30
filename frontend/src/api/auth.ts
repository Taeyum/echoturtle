import type { InternalAxiosRequestConfig } from 'axios'
import { apiClient } from './client'
import { getOrCreateDeviceId } from '@/utils/deviceId'
import type { AuthSessionResponse, TokenRefreshResponse, GuestClaimResponse } from '@/types/auth'

interface OAuthCallbackBody {
  authorizationCode: string
  redirectUri: string
  deviceId: string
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

  refresh: (config?: InternalAxiosRequestConfig) =>
    apiClient.post<TokenRefreshResponse>('/auth/token/refresh', undefined, config),

  refreshLegacy: (
    body: { refreshToken: string },
    config?: InternalAxiosRequestConfig,
  ) => apiClient.post<TokenRefreshResponse>('/auth/token/refresh', body, config),

  logout: () =>
    apiClient.delete<void>('/auth/token/refresh'),

  guestClaim: () =>
    apiClient.post<GuestClaimResponse>('/auth/guest/claim'),
}
