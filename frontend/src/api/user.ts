import { apiClient } from './client'
import type {
  UserProfileResponse,
  UserProfileUpdateResponse,
} from '@/types'

export const userApi = {
  getMe: () =>
    apiClient.get<UserProfileResponse>('/users/me'),

  updateProfile: (patch: { nickname?: string }) =>
    apiClient.patch<UserProfileUpdateResponse>('/users/me', patch),

  deleteAccount: () =>
    apiClient.delete('/users/me'),
}
