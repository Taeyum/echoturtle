import { apiClient } from './client'
import type {
  CumulativeRankingResponse,
  TurtleActivityCursorResponse,
  TurtleBadgeResponse,
  TurtleStatsResponse,
} from '@/types/turtle'

export const turtleApi = {
  getMyTurtle: () =>
    apiClient.get<TurtleStatsResponse>('/turtles/me'),

  getActivities: (params?: { cursor?: string; limit?: number }) =>
    apiClient.get<TurtleActivityCursorResponse>('/turtles/me/activities', { params }),

  getBadges: () =>
    apiClient.get<TurtleBadgeResponse[]>('/turtles/me/badges'),

  getCumulativeRanking: (params?: { size?: number }) =>
    apiClient.get<CumulativeRankingResponse>('/rankings/cumulative', { params }),
}
