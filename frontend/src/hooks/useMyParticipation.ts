import { useQuery, useQueryClient } from '@tanstack/react-query'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'

const participationKey = (raidId: string | number) => ['participation', String(raidId)] as const

/**
 * 특정 레이드에 대한 내 참여 상태를 조회.
 *
 * SHORT-TERM: 백엔드가 GET /participations/me (또는 /raids/{id}/participations/me)
 * 를 제공하기 전까지 /users/me/participations 전체를 받아 raidId 로 필터한다.
 * BE endpoint 도입 시 아래 SWAP POINT 로 표시된 블록만 단일 호출로 교체.
 */
export function useMyParticipation(raidId: string | number) {
  const queryClient = useQueryClient()
  const key = participationKey(raidId)

  return useQuery<ParticipationResponse | null>({
    queryKey: key,
    queryFn: async () => {
      const cached = queryClient.getQueryData<ParticipationResponse>(key)
      if (cached) return cached

      // SWAP POINT — BE 가 GET /raids/{id}/participations/me 를 제공하면 아래 두 줄을:
      //   const { data } = await participationApi.getForRaid(raidId)
      //   return data ?? null
      // 로 정정한다.
      const { data } = await participationApi.getMyHistory({ size: 100 })
      const numericRaidId = Number(raidId)
      const found = data.items.find((p) =>
        Number.isNaN(numericRaidId) ? String(p.raidId) === String(raidId) : p.raidId === numericRaidId,
      )
      return found ?? null
    },
    staleTime: 30_000,
  })
}
