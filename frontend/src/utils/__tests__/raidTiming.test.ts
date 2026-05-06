import { describe, expect, it } from 'vitest'
import { isRaidExpired } from '@/utils/raidTiming'
import type { Raid } from '@/types'

function buildRaid(overrides: Partial<Raid>): Raid {
  return {
    raidId: 'raid-1',
    raidType: 'OFFICIAL',
    title: '테스트 레이드',
    description: '',
    location: '',
    lat: 0,
    lng: 0,
    status: 'SCHEDULED',
    scheduledAt: new Date(Date.now() + 60_000).toISOString(),
    startedAt: null,
    endsAt: null,
    targetCount: 10,
    participantCount: 0,
    collectedCount: 0,
    uncollectedCount: 0,
    expired: false,
    ...overrides,
  }
}

describe('isRaidExpired', () => {
  it('expired=true, status=SCHEDULED, endsAt=미래 → true (server SoT 우선)', () => {
    const raid = buildRaid({
      expired: true,
      status: 'SCHEDULED',
      endsAt: new Date(Date.now() + 60_000).toISOString(),
    })
    expect(isRaidExpired(raid)).toBe(true)
  })

  it('expired=false, status=SCHEDULED, endsAt=과거 → false (split brain 차단)', () => {
    const raid = buildRaid({
      expired: false,
      status: 'SCHEDULED',
      endsAt: new Date(Date.now() - 60_000).toISOString(),
    })
    expect(isRaidExpired(raid)).toBe(false)
  })

  it('expired=true, status=COMPLETED → false (완료된 raid 는 expired 무시)', () => {
    const raid = buildRaid({
      expired: true,
      status: 'COMPLETED',
    })
    expect(isRaidExpired(raid)).toBe(false)
  })

  it('expired=true, status=CANCELLED → false (취소된 raid 는 expired 무시)', () => {
    const raid = buildRaid({
      expired: true,
      status: 'CANCELLED',
    })
    expect(isRaidExpired(raid)).toBe(false)
  })

  it('expired=true, status=ACTIVE, endsAt=과거 → true (server SoT — ACTIVE 중 endAt 경과 윈도우)', () => {
    const raid = buildRaid({
      expired: true,
      status: 'ACTIVE',
      endsAt: new Date(Date.now() - 60_000).toISOString(),
    })
    expect(isRaidExpired(raid)).toBe(true)
  })
})
