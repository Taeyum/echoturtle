import { raidApi } from './raid'
import { apiClient } from './client'
import { toHomeStatus } from './mappers/homeMapper'
import { toRaid, type RawRaidResponse } from './mappers/raidMapper'
import type { HomeStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'
import { isRaidExpired } from '@/utils/raidTiming'

export const homeApi = {
  getActive: async (): Promise<HomeStatus> => {
    const [{ data }, { data: idleRaids }, citizenRaids] = await Promise.all([
      apiClient.get<HomeActiveResponse>('/home/active'),
      apiClient.get<RawRaidResponse[]>('/raids/home/idle'),
      raidApi.getCitizenRaids({ page: 0, size: 20 }),
    ])

    const upcomingRaid = idleRaids
      .map((raid) => toRaid(raid))
      .find((raid) => raid.raidType === 'OFFICIAL' && !isRaidExpired(raid)) ?? null

    return toHomeStatus(data, {
      upcomingRaid,
      activeUserRaids: citizenRaids.items.filter((raid) => raid.status === 'ACTIVE' && !isRaidExpired(raid)),
    })
  },
}
