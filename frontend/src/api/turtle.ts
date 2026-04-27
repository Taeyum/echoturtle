import { apiClient } from './client'
import type {
  TurtleActivityCursorResponse,
  TurtleBadgeResponse,
  TurtleStatsResponse,
  WeeklyRankingResponse,
} from '@/types/turtle'

export const turtleApi = {
  getMyTurtle: () =>
    apiClient.get<TurtleStatsResponse>('/turtles/me'),

  getActivities: (params?: { cursor?: string; limit?: number }) =>
    apiClient.get<TurtleActivityCursorResponse>('/turtles/me/activities', { params }),

  getBadges: () =>
    apiClient.get<TurtleBadgeResponse[]>('/turtles/me/badges'),

  getWeeklyRanking: (params?: { weekStart?: string; size?: number }) =>
    apiClient.get<WeeklyRankingResponse>('/rankings/weekly', { params }),
}
