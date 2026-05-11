import { describe, expect, it } from 'vitest'
import type { HeatmapDetailResponse } from '@/types'

function resolveUncollected(
  heatmapDetail: HeatmapDetailResponse | undefined,
  isLoading: boolean,
): number | string {
  return isLoading ? '...' : (heatmapDetail?.summary.uncollected ?? '-')
}

const baseSummary: HeatmapDetailResponse['summary'] = {
  totalCount: 10,
  participants: 5,
  tileCount: 3,
  uncollected: 0,
}

const baseDetail: HeatmapDetailResponse = {
  raidId: 'raid-1',
  raidTitle: 'test',
  date: '2026-05-08',
  summary: baseSummary,
  tiles: [],
  collectionByType: [],
}

describe('HeatmapDetailResponse.summary.uncollected nullable 처리', () => {
  it('uncollected 가 숫자이면 해당 값을 그대로 반환한다', () => {
    const detail = { ...baseDetail, summary: { ...baseSummary, uncollected: 7 } }
    expect(resolveUncollected(detail, false)).toBe(7)
  })

  it('uncollected 가 0 이면 0을 반환한다 (미수거 0건과 null 미지원을 구분한다)', () => {
    const detail = { ...baseDetail, summary: { ...baseSummary, uncollected: 0 } }
    expect(resolveUncollected(detail, false)).toBe(0)
  })

  it('uncollected 가 null 이면 "-" 로 fallback 된다 (source 미확보 상태)', () => {
    const detail: HeatmapDetailResponse = {
      ...baseDetail,
      summary: { ...baseSummary, uncollected: null },
    }
    expect(resolveUncollected(detail, false)).toBe('-')
  })

  it('heatmap 로딩 완료 후 summary가 없으면 "-"를 반환한다', () => {
    expect(resolveUncollected(undefined, false)).toBe('-')
  })

  it('heatmap 로딩 중(isLoading=true)이면 "..."를 반환한다', () => {
    expect(resolveUncollected(undefined, true)).toBe('...')
  })

  it('isLoading=false, summary=undefined 이면 "-"를 반환한다', () => {
    expect(resolveUncollected(undefined, false)).toBe('-')
  })
})
