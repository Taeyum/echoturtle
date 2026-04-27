import { apiClient } from './client'
import { toHomeStatus } from './mappers/homeMapper'
import type { HomeStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'

export const homeApi = {
  getActive: async (): Promise<HomeStatus> => {
    const { data } = await apiClient.get<HomeActiveResponse>('/home/active')
    return toHomeStatus(data)
  },
}
