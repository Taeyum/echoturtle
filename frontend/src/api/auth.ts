import { apiClient } from './client'
import type { AuthTokens, AuthResponse } from '@/types'

export const authApi = {
  googleCallback: (code: string) =>
    apiClient.post<AuthResponse>('/auth/google/callback', { code }),

  kakaoCallback: (code: string) =>
    apiClient.post<AuthResponse>('/auth/kakao/callback', { code }),

  refresh: (refreshToken: string) =>
    apiClient.post<AuthTokens>('/auth/refresh', { refreshToken }),

  logout: () =>
    apiClient.post('/auth/logout'),
}
