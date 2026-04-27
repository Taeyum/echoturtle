import { raidApi } from './raid'
import { apiClient } from './client'
import { toHomeStatus } from './mappers/homeMapper'
import { toRaid, type RawRaidResponse } from './mappers/raidMapper'
import type { HomeStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'

export const homeApi = {
  getActive: async (): Promise<HomeStatus> => {
    const [{ data }, { data: idleRaids }, citizenRaids] = await Promise.all([
      apiClient.get<HomeActiveResponse>('/home/active'),
      apiClient.get<RawRaidResponse[]>('/raids/home/idle'),
      raidApi.getCitizenRaids({ page: 0, size: 20 }),
    ])

    return toHomeStatus(data, {
      upcomingRaid: idleRaids[0] ? toRaid(idleRaids[0]) : null,
      activeUserRaids: citizenRaids.items.filter((raid) => raid.status === 'ACTIVE'),
    })
  },
}
