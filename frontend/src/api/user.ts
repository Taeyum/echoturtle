import { apiClient } from './client'
import type {
  AdminUserRoleChangeResponse,
  AdminUserSearchResponse,
  NicknameCheckResponse,
  UserProfileResponse,
  UserProfileUpdateResponse,
  UserRole,
} from '@/types'

export const userApi = {
  getMe: () =>
    apiClient.get<UserProfileResponse>('/users/me'),

  updateProfile: (patch: { nickname?: string; profileImageUrl?: string | null }) =>
    apiClient.patch<UserProfileUpdateResponse>('/users/me', patch),

  checkNickname: (nickname: string) =>
    apiClient.get<NicknameCheckResponse>('/users/nickname/check', {
      params: { nickname },
    }),

  searchUserByEmail: (email: string) =>
    apiClient.get<AdminUserSearchResponse>('/admin/users/search', {
      params: { email },
    }),

  changeUserRole: (userId: string, newRole: UserRole) =>
    apiClient.patch<AdminUserRoleChangeResponse>(`/admin/users/${userId}/role`, { newRole }),

  deleteAccount: () =>
    apiClient.delete('/users/me'),
}
