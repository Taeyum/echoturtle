import { apiClient } from './client'
import type {
  AdminUserRoleChangeResponse,
  AdminUserSearchResponse,
  UserProfileResponse,
  UserProfileUpdateResponse,
  UserRole,
} from '@/types'

export const userApi = {
  getMe: () =>
    apiClient.get<UserProfileResponse>('/users/me'),

  updateProfile: (patch: { nickname?: string; profileImageUrl?: string | null }) =>
    apiClient.patch<UserProfileUpdateResponse>('/users/me', patch),

  searchUserByEmail: (email: string) =>
    apiClient.get<AdminUserSearchResponse>('/admin/users/search', {
      params: { email },
    }),

  changeUserRole: (userId: string, newRole: UserRole) =>
    apiClient.patch<AdminUserRoleChangeResponse>(`/admin/users/${userId}/role`, { newRole }),

  deleteAccount: () =>
    apiClient.delete('/users/me'),
}
