import { useMutation, useQueryClient } from '@tanstack/react-query'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'

const participationKey = (raidId: string | number) => ['participation', String(raidId)] as const

/**
 * 레이드 참여 상태를 react-query 캐시 (`['participation', raidId]`) 에 저장한다.
 * apply 가 성공하면 캐시에 ParticipationResponse 가 들어가고,
 * cancel 은 그 캐시에서 participationId 를 추출해 호출한다.
 */
export function useRaidParticipation(raidId: string | number) {
  const queryClient = useQueryClient()
  const key = participationKey(raidId)

  const apply = useMutation({
    mutationFn: () => participationApi.apply(raidId).then((r) => r.data),
    onSuccess: (data) => {
      queryClient.setQueryData<ParticipationResponse>(key, data)
    },
  })

  const cancel = useMutation({
    mutationFn: () => {
      const cached = queryClient.getQueryData<ParticipationResponse>(key)
      if (!cached) {
        throw new Error('participation not found in cache')
      }
      return participationApi.cancel(cached.id).then(() => cached.id)
    },
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: key })
    },
  })

  return { apply, cancel, queryKey: key }
}
