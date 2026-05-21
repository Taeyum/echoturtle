import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState, useEffect } from 'react'
import type { InternalAxiosRequestConfig } from 'axios'
import { authApi } from '@/api/auth'
import { userApi } from '@/api/user'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'

// Pages
import OnboardingPage       from '@/pages/onboarding/OnboardingPage'
import HomePage             from '@/pages/home/HomePage'
import RecordListPage       from '@/pages/record/RecordListPage'
import RecordDetailPage     from '@/pages/record/RecordDetailPage'
import UserRecordDetailPage from '@/pages/record/UserRecordDetailPage'
import RaidPage             from '@/pages/raid/RaidPage'
import RaidExplorePage      from '@/pages/raid/RaidExplorePage'
import RaidDetailPage       from '@/pages/raid/RaidDetailPage'
import RobotControlPage     from '@/pages/raid/RobotControlPage'
import RaidCreatePage       from '@/pages/raid/RaidCreatePage'
import QrVerifyDeepLinkPage from '@/pages/raid/QrVerifyDeepLinkPage'
import MyTurtlePage         from '@/pages/turtle/MyTurtlePage'
import QrSharePage          from '@/pages/share/QrSharePage'
import LoginPage            from '@/pages/auth/LoginPage'
import SignupPage           from '@/pages/auth/SignupPage'
import SignupNicknamePage   from '@/pages/auth/SignupNicknamePage'
import MyInfoPage           from '@/pages/myinfo/MyInfoPage'
import NotificationPage     from '@/pages/notification/NotificationPage'
import NotificationToastViewport from '@/components/notification/NotificationToastViewport'
import { useNotificationSocket } from '@/hooks/useNotificationSocket'

// Layout
import BottomNav from '@/components/common/BottomNav'
import GlobalHeader from '@/components/common/GlobalHeader'

const AUTH_WAS_ACTIVE_KEY = 'auth-was-active'

let bootstrapAttempted = false
let bootstrapRefreshPromise: Promise<void> | null = null

async function runBootstrap() {
  if (bootstrapAttempted) {
    return bootstrapRefreshPromise ?? Promise.resolve()
  }
  bootstrapAttempted = true

  const wasActive = localStorage.getItem(AUTH_WAS_ACTIVE_KEY) === 'true'
  if (!wasActive) {
    return
  }

  bootstrapRefreshPromise = (async () => {
    try {
      const { data } = await authApi.refresh({
        _isBootstrap: true,
      } as InternalAxiosRequestConfig)
      useAuthStore.getState().setAccessToken(data.accessToken)
      // backend DB 최신 user 로 store hydrate — zustand persist localStorage 의 stale
      // user.nickname 을 자동 교체. /users/me 가 일시적 실패해도 access token 은 유효하므로
      // session 자체는 유지. 다음 navigation 의 useQuery 가 다시 갱신을 시도한다.
      try {
        const meRes = await userApi.getMe()
        const u = meRes.data
        const current = useAuthStore.getState().user
        useAuthStore.getState().setUser({
          userId: u.id,
          nickname: u.nickname ?? '',
          profileImage: u.profileImageUrl ?? null,
          socialProvider: current?.socialProvider,
          socialEmail: u.email ?? current?.socialEmail ?? '',
          createdAt: u.createdAt,
          id: u.id,
          accountState: u.accountState,
          role: u.role ?? null,
          guestId: u.guestId ?? null,
          email: u.email ?? null,
          promotedAt: u.promotedAt ?? null,
          anonymizedAt: u.anonymizedAt ?? null,
          lastActiveAt: u.lastActiveAt ?? null,
        })
      } catch {
        // /users/me 실패는 fatal 이 아님 — access token 만 유효하면 SPA 동작 유지
      }
    } catch {
      useAuthStore.getState().clearSession()
    } finally {
      bootstrapRefreshPromise = null
    }
  })()

  return bootstrapRefreshPromise
}

function AuthInitializer({ children }: { children: React.ReactNode }) {
  const [ready, setReady] = useState(false)

  useEffect(() => {
    void runBootstrap().finally(() => {
      setReady(true)
    })
  }, [])

  if (!ready) return null
  return <>{children}</>
}

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 1000 * 30,
    },
  },
})

/** 로그인 필요 라우트 */
function PrivateRoute({ children }: { children: React.ReactNode }) {
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const location   = useLocation()
  if (!isLoggedIn) {
    return <Navigate to={ROUTES.LOGIN} state={{ from: location }} replace />
  }
  return <>{children}</>
}

/** BottomNav & GlobalHeader를 숨길 경로 */
const NO_NAV_PATHS = [
  ROUTES.ONBOARDING,
  ROUTES.LOGIN,
  ROUTES.SIGNUP,
  ROUTES.SIGNUP_NICKNAME,
  ROUTES.NOTIFICATIONS,
]

function shouldStartOnboarding(search: string) {
  const params = new URLSearchParams(search)
  const fromQr = params.get('from') === 'qr'
  const onboardingDone = localStorage.getItem('onboarding_done') === 'true'
  return fromQr && !onboardingDone
}

function Layout() {
  const location = useLocation()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const showNav  = !NO_NAV_PATHS.some((p) => location.pathname.startsWith(p))
  useNotificationSocket(isLoggedIn)

  if (location.pathname === ROUTES.HOME && shouldStartOnboarding(location.search)) {
    return <Navigate to={`${ROUTES.ONBOARDING}?from=qr`} replace />
  }

  if (location.pathname === ROUTES.ONBOARDING && !shouldStartOnboarding(location.search)) {
    return <Navigate to={ROUTES.HOME} replace />
  }

  return (
    <div className="flex flex-col h-full">
      {showNav && <GlobalHeader />}
      <NotificationToastViewport />
      <main className={`min-h-0 flex-1 ${showNav ? 'overflow-y-auto pb-16' : 'overflow-hidden'}`}>
        <Routes>
          {/* 공개 라우트 */}
          <Route path={ROUTES.ONBOARDING}    element={<OnboardingPage />} />
          <Route path={ROUTES.HOME}          element={<HomePage />} />
          <Route path={ROUTES.RECORD_LIST}   element={<RecordListPage />} />
          <Route path={ROUTES.RECORD_DETAIL} element={<RecordDetailPage />} />
          <Route path={ROUTES.USER_RECORD}   element={<UserRecordDetailPage />} />
          <Route path={ROUTES.RAID}          element={<RaidPage />} />
          <Route path={ROUTES.RAID_EXPLORE}  element={<RaidExplorePage />} />
          <Route path={ROUTES.RAID_DETAIL}   element={<RaidDetailPage />} />
          <Route path={ROUTES.RAID_CONTROL} element={
            <PrivateRoute><RobotControlPage /></PrivateRoute>
          } />
          <Route path={ROUTES.SHARE}         element={<QrSharePage />} />
          <Route path={ROUTES.QR_VERIFY}     element={<QrVerifyDeepLinkPage />} />
          <Route path={ROUTES.LOGIN}         element={<LoginPage />} />
          <Route path={ROUTES.SIGNUP}        element={<SignupPage />} />

          {/* 로그인 필요 라우트 */}
          <Route path={ROUTES.SIGNUP_NICKNAME} element={
            <PrivateRoute><SignupNicknamePage /></PrivateRoute>
          } />
          <Route path={ROUTES.RAID_CREATE} element={
            <PrivateRoute><RaidCreatePage /></PrivateRoute>
          } />
          <Route path={ROUTES.RAID_EDIT} element={
            <PrivateRoute><RaidCreatePage /></PrivateRoute>
          } />
          <Route path={ROUTES.TURTLE} element={
            <PrivateRoute><MyTurtlePage /></PrivateRoute>
          } />
          <Route path={ROUTES.MY_INFO} element={
            <PrivateRoute><MyInfoPage /></PrivateRoute>
          } />
          <Route path={ROUTES.NOTIFICATIONS} element={
            <PrivateRoute><NotificationPage /></PrivateRoute>
          } />

          {/* 404 → 홈 */}
          <Route path="*" element={<Navigate to={ROUTES.HOME} replace />} />
        </Routes>
      </main>
      {showNav && <BottomNav />}
    </div>
  )
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AuthInitializer>
          <Layout />
        </AuthInitializer>
      </BrowserRouter>
    </QueryClientProvider>
  )
}
