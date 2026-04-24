import { apiClient } from './client'
import type { HomeStatus } from '@/types'

export const homeApi = {
  getStatus: (mode?: 'active' | 'idle') =>
    apiClient.get<HomeStatus>('/home/status', { params: mode ? { mode } : undefined }),
}
