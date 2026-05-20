import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import QrVerifyDeepLinkPage from './QrVerifyDeepLinkPage'
import { useAuthStore } from '@/stores/useAuthStore'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'
import type { VerifyResponse } from '@/types'

// react-router-dom 의 useNavigate 를 spy 로 교체 — 페이지가 호출한 navigate 인자를 검사
const navigateSpy = vi.fn()
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom')
  return {
    ...actual,
    useNavigate: () => navigateSpy,
  }
})

// useMyParticipation 을 mock 하여 participation lookup 분기를 테스트 단위로 직접 제어
const mockUseMyParticipation = vi.fn()
vi.mock('@/hooks/useMyParticipation', () => ({
  useMyParticipation: (raidId: string, enabled: boolean) =>
    mockUseMyParticipation(raidId, enabled),
}))

// 실제 axios 호출을 끊고 verify 결과만 결정한다
vi.mock('@/api/participation', () => ({
  participationApi: {
    verify: vi.fn(),
  },
}))

const MOCK_PARTICIPATION: ParticipationResponse = {
  id: 'p-1',
  raidId: 'r-1',
  userId: 'u-1',
  user: {
    id: 'u-1',
    accountState: 'REGISTERED',
    role: 'CITIZEN',
    nickname: '테스트',
  },
  actorStateAtCreation: 'REGISTERED',
  status: 'APPLIED',
  appliedAt: '2026-05-21T00:00:00Z',
  verifiedAt: null,
  completedAt: null,
  cancelledAt: null,
}

const MOCK_VERIFY: VerifyResponse = {
  id: 'p-1',
  participationId: 'p-1',
  raidId: 'r-1',
  userId: 'u-1',
  actorStateAtCreation: 'REGISTERED',
  status: 'VERIFIED',
  verifiedAt: '2026-05-21T00:05:00Z',
}

function setLoggedIn(loggedIn: boolean) {
  const store = useAuthStore.getState()
  if (loggedIn) {
    store.setSession('test-token', {
      userId: 'u-1',
      nickname: '테스트',
      profileImage: null,
      socialEmail: 'test@example.com',
      createdAt: '2026-01-01T00:00:00Z',
      id: 'u-1',
      accountState: 'REGISTERED',
      role: 'USER',
      guestId: null,
      email: 'test@example.com',
      promotedAt: null,
      anonymizedAt: null,
      lastActiveAt: null,
    })
  } else {
    store.clearSession()
  }
}

function renderPage(path: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/r/:raidId/verify" element={<QrVerifyDeepLinkPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('QrVerifyDeepLinkPage', () => {
  beforeEach(() => {
    navigateSpy.mockReset()
    mockUseMyParticipation.mockReset()
    vi.mocked(participationApi.verify).mockReset()
    setLoggedIn(true)
  })

  it('token query 가 없으면 유효하지 않은 QR 안내를 표시한다', () => {
    mockUseMyParticipation.mockReturnValue({ data: null, isPending: false })
    renderPage('/r/r-1/verify')

    expect(screen.getByText('유효하지 않은 QR 코드')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '레이드 페이지로 돌아가기' })).toBeInTheDocument()
  })

  it('미로그인 상태이면 로그인 페이지로 redirect 한다', async () => {
    setLoggedIn(false)
    mockUseMyParticipation.mockReturnValue({ data: null, isPending: false })

    renderPage('/r/r-1/verify?token=raw-abc')

    await waitFor(() => {
      expect(navigateSpy).toHaveBeenCalledWith(
        '/login?redirect=' + encodeURIComponent('/r/r-1/verify?token=raw-abc'),
        { replace: true },
      )
    })
  })

  it('participation 이 없으면 참여 신청 안내를 표시한다', async () => {
    mockUseMyParticipation.mockReturnValue({ data: null, isPending: false })

    renderPage('/r/r-1/verify?token=raw-abc')

    await waitFor(() => {
      expect(screen.getByText('먼저 참여 신청을 해주세요')).toBeInTheDocument()
    })
    expect(participationApi.verify).not.toHaveBeenCalled()
  })

  it('verify 성공 시 결과 화면을 표시한다', async () => {
    mockUseMyParticipation.mockReturnValue({ data: MOCK_PARTICIPATION, isPending: false })
    vi.mocked(participationApi.verify).mockResolvedValue({ data: MOCK_VERIFY } as Awaited<
      ReturnType<typeof participationApi.verify>
    >)

    renderPage('/r/r-1/verify?token=raw-abc')

    await waitFor(() => {
      expect(screen.getByText('참여 인증 완료')).toBeInTheDocument()
    })
    expect(participationApi.verify).toHaveBeenCalledWith('p-1', { qrToken: 'raw-abc' })
  })

  it('verify 실패 (ENG_015) 시 만료 메시지를 표시한다', async () => {
    mockUseMyParticipation.mockReturnValue({ data: MOCK_PARTICIPATION, isPending: false })
    vi.mocked(participationApi.verify).mockRejectedValue({
      response: { data: { code: 'ENG_015' } },
    })

    renderPage('/r/r-1/verify?token=raw-abc')

    await waitFor(() => {
      expect(screen.getByText('이미 만료된 플로깅이에요')).toBeInTheDocument()
    })
  })
})
