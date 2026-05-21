import { useMutation, useQueryClient } from '@tanstack/react-query'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'

const participationKey = (raidId: string) => ['participation', raidId] as const

/**
 * 레이드 참여 상태를 react-query 캐시 (`['participation', raidId]`) 에 저장한다.
 * apply 가 성공하면 캐시에 ParticipationResponse 가 들어가고,
 * cancel 은 그 캐시에서 participationId 를 추출해 호출한다.
 */
export function useRaidParticipation(raidId: string) {
  const queryClient = useQueryClient()
  const key = participationKey(raidId)

  const apply = useMutation({
    mutationFn: () => participationApi.apply(raidId).then((r) => r.data),
    onSuccess: (data) => {
      queryClient.setQueryData<ParticipationResponse>(key, data)
      void queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      void queryClient.invalidateQueries({ queryKey: ['raid', raidId] })
      void queryClient.invalidateQueries({ queryKey: ['raids'] })
      void queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      void queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      void queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
      void queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
      void queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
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
      void queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      void queryClient.invalidateQueries({ queryKey: ['raid', raidId] })
      void queryClient.invalidateQueries({ queryKey: ['raids'] })
      void queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      void queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      void queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
    },
  })

  return { apply, cancel, queryKey: key }
}
