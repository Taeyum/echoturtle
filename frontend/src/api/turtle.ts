import { apiClient } from './client'
import type { MyTurtle, Activity, PagedResponse } from '@/types'

export const turtleApi = {
  getMyTurtle: () =>
    apiClient.get<MyTurtle>('/my-turtle'),

  getActivities: (params?: { page?: number; size?: number }) =>
    apiClient.get<PagedResponse<Activity>>('/my-turtle/activities', { params }),
}
