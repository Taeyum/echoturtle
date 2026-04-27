import type { HomeStatus } from '@/types'
import type { HomeActiveResponse } from '@/types/home'

/** 신규 BE 응답을 기존 화면이 사용하는 HomeStatus 형태로 어댑팅. */
export function toHomeStatus(res: HomeActiveResponse): HomeStatus {
  return {
    raid: {
      isActive: res.hasActiveRaid,
      currentRaid: null,  // BE 가 활성 레이드 상세를 별도 endpoint 로 분리 — UI 는 hasActiveRaid 기반 표시
      upcomingRaid: null,
    },
    summary: {
      mode: 'today',
      collectedCount: res.todayStats?.totalPickups ?? 0,
      participantCount: 0,  // todayStats 에 참여자 수가 없음 — 0 으로 채우고 화면에서 N/A 처리
    },
    turtles: [],  // robots 정보는 별도 endpoint 또는 socket 으로 들어옴 — 본 응답에서는 비움
    activeUserRaids: [],
  }
}
