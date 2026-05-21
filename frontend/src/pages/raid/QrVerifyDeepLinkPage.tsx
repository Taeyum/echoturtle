import { useEffect, useRef, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { Check, X } from 'lucide-react'
import { participationApi } from '@/api/participation'
import { useMyParticipation } from '@/hooks/useMyParticipation'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import type { VerifyResponse } from '@/types'

/**
 * QR 인증 결과 화면 자동 redirect 지연 (ms).
 */
const REDIRECT_DELAY_MS = 2500

/**
 * 도메인 에러 코드 → 사용자 노출 메시지 매핑.
 * QrScannerSheet 의 ERROR_MESSAGES 와 동일하게 유지하여 화면 간 일관성 보장.
 */
const ERROR_MESSAGES: Record<string, string> = {
  ENG_007: '이미 사용된 QR 코드예요',
  ENG_008: '유효하지 않은 QR 코드예요',
  ENG_009: '아직 시작되지 않았거나 종료된 플로깅이에요',
  ENG_012: '이미 참여 인증이 완료되었어요',
  ENG_015: '이미 만료된 플로깅이에요',
  ENG_016: '호스트가 QR 코드를 다시 발급해야 해요',
}

/**
 * Axios / fetch 예외에서 백엔드 도메인 코드 (ENG_XXX) 를 추출한다.
 * QrScannerSheet 와 동일 로직이므로 둘 사이 동작 차이가 발생하지 않는다.
 */
function getErrorCode(err: unknown): string {
  if (typeof err !== 'object' || err === null) return ''
  const maybe = err as {
    code?: unknown
    response?: { data?: { code?: unknown } }
  }
  if (typeof maybe.code === 'string') return maybe.code
  if (typeof maybe.response?.data?.code === 'string') return maybe.response.data.code
  return ''
}

/**
 * verify API 호출 이후의 UI 상태.
 *
 * idle / no-token / no-participation 은 props 와 query 결과로부터 파생되므로
 * state 로 저장하지 않고 render 시점에 계산한다 (React 19 effect-안에서-setState 회피).
 */
type Phase = 'idle' | 'verifying' | 'success' | 'error'

/**
 * OS 카메라 / 카카오톡 QR / Google Lens 등 외부 스캐너로 호스트 QR (URL 형태) 을
 * 인식했을 때 PWA 가 자동으로 진입하는 deep-link 페이지.
 *
 * URL 형식: `/r/{raidId}/verify?token={raw}`
 *
 * 진입 시 단계:
 *  1. token query 없음 → "유효하지 않은 QR" 안내
 *  2. 미로그인 → `/login?redirect=...` 으로 이동 (로그인 후 본 페이지로 복귀)
 *  3. 참여 신청 이력 없음 → "먼저 참여 신청을 해주세요" 안내
 *  4. 참여 이력 있음 → `participationApi.verify` 호출 → 결과 화면
 */
export default function QrVerifyDeepLinkPage() {
  const { raidId } = useParams<{ raidId: string }>()
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const user = useAuthStore((s) => s.user)
  const accessToken = useAuthStore((s) => s.accessToken)
  const isLoggedIn = !!accessToken && !!user

  const [phase, setPhase] = useState<Phase>('idle')
  const [errorMsg, setErrorMsg] = useState('')
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const triggeredRef = useRef(false)

  const participationEnabled = isLoggedIn && !!raidId && !!token
  const { data: participation, isPending: participationPending } = useMyParticipation(
    raidId ?? '',
    participationEnabled,
  )

  // 미로그인 — 로그인 페이지로 redirect (현재 URL 보존)
  useEffect(() => {
    if (!token || !raidId) return
    if (isLoggedIn) return
    const back = buildRoute.qrVerify(raidId, token)
    navigate(`${ROUTES.LOGIN}?redirect=${encodeURIComponent(back)}`, { replace: true })
  }, [isLoggedIn, raidId, token, navigate])

  // participation 조회 완료 → verify 호출 (외부 부수효과). setPhase 는 callback 안에서만 발생
  useEffect(() => {
    if (!isLoggedIn || !raidId || !token) return
    if (participationPending) return
    if (!participation) return
    if (triggeredRef.current) return

    triggeredRef.current = true

    // setPhase('verifying') 는 외부 API 호출 직전이지만 effect 본문에서 호출하면
    // react-hooks/set-state-in-effect 가 발동한다. micro-task 로 미뤄 callback 흐름에서만
    // setState 가 발생하도록 정렬한다.
    Promise.resolve().then(() => setPhase('verifying'))

    participationApi
      .verify(participation.id, { qrToken: token })
      .then((res) => {
        setVerifyResult(res.data)
        setPhase('success')
        // 관련 쿼리 invalidation — 화면 다른 영역도 최신화
        queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
        queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
        queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'badges'] })
        queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
        queryClient.invalidateQueries({ queryKey: ['raids'] })
        queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
        queryClient.invalidateQueries({ queryKey: ['participation', String(raidId)] })
      })
      .catch((err: unknown) => {
        const code = getErrorCode(err)
        setErrorMsg(ERROR_MESSAGES[code] ?? '인증에 실패했어요. 다시 시도해주세요.')
        setPhase('error')
      })
  }, [isLoggedIn, raidId, token, participation, participationPending, queryClient])

  // 성공 시 자동 redirect — 사용자가 즉시 이동 버튼을 누르지 않아도 레이드 페이지로 복귀
  useEffect(() => {
    if (phase !== 'success' || !raidId) return
    const t = window.setTimeout(() => {
      navigate(buildRoute.raidDetail(raidId), { replace: true })
    }, REDIRECT_DELAY_MS)
    return () => window.clearTimeout(t)
  }, [phase, raidId, navigate])

  // === Render ===
  //
  // no-token / no-participation 같은 derived state 는 state 가 아닌 입력 분기로 표현하여
  // 'react-hooks/set-state-in-effect' 안티패턴을 피한다. phase state 는 외부 부수효과
  // (verify API 호출 → success / error) 만 표현한다.

  if (!token || !raidId) {
    return (
      <CenterCard
        title="유효하지 않은 QR 코드"
        message="QR 코드 정보가 누락되었어요. 다시 스캔해 주세요."
        actionLabel={raidId ? '레이드 페이지로 돌아가기' : '홈으로 가기'}
        onAction={() => navigate(raidId ? buildRoute.raidDetail(raidId) : ROUTES.HOME, { replace: true })}
        tone="error"
      />
    )
  }

  if (!isLoggedIn) {
    // login redirect 가 effect 에서 처리되므로 잠시 빈 화면
    return null
  }

  if (phase === 'verifying') {
    return <CenterCard title="QR 인증 중..." message="잠시만 기다려 주세요" tone="info" loading />
  }

  if (phase === 'error') {
    return (
      <CenterCard
        title="인증 실패"
        message={errorMsg}
        actionLabel="레이드 페이지로 돌아가기"
        onAction={() => navigate(raidId ? buildRoute.raidDetail(raidId) : ROUTES.HOME, { replace: true })}
        tone="error"
      />
    )
  }

  if (phase === 'success') {
    return (
      <CenterCard
        title="참여 인증 완료"
        message="잠시 후 레이드 페이지로 이동해요"
        actionLabel="지금 이동"
        onAction={() => navigate(raidId ? buildRoute.raidDetail(raidId) : ROUTES.HOME, { replace: true })}
        tone="success"
        verifiedAt={verifyResult?.verifiedAt}
      />
    )
  }

  // phase === 'idle' — verify API 호출 전 분기
  if (participationPending) {
    return <CenterCard title="참여 정보를 확인하고 있어요" message="잠시만 기다려 주세요" tone="info" />
  }

  if (!participation) {
    return (
      <CenterCard
        title="먼저 참여 신청을 해주세요"
        message="QR 인증은 참여 신청 후에만 가능해요."
        actionLabel="레이드 페이지로 이동"
        onAction={() => navigate(raidId ? buildRoute.raidDetail(raidId) : ROUTES.HOME, { replace: true })}
        tone="error"
      />
    )
  }

  // participation lookup 완료 → effect 가 verify API 를 트리거하는 중. 잠시 로딩
  return <CenterCard title="QR 인증 준비 중..." message="잠시만 기다려 주세요" tone="info" loading />
}

interface CenterCardProps {
  title: string
  message: string
  actionLabel?: string
  onAction?: () => void
  tone: 'info' | 'success' | 'error'
  loading?: boolean
  verifiedAt?: string
}

function CenterCard({ title, message, actionLabel, onAction, tone, loading, verifiedAt }: CenterCardProps) {
  const iconColor =
    tone === 'success' ? 'bg-primary-500' : tone === 'error' ? 'bg-red-500' : 'bg-gray-300'

  return (
    <div className="flex h-full flex-col items-center justify-center bg-white px-6">
      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.35 }}
        className="flex w-full max-w-sm flex-col items-center gap-5 rounded-2xl border border-gray-100 bg-white p-7 shadow-sm"
      >
        <div
          className={`flex h-14 w-14 items-center justify-center rounded-full ${iconColor}`}
          aria-hidden
        >
          {loading ? (
            <span className="h-6 w-6 animate-spin rounded-full border-[3px] border-white/30 border-t-white" />
          ) : tone === 'success' ? (
            <Check className="text-white" size={28} />
          ) : tone === 'error' ? (
            <X className="text-white" size={28} />
          ) : (
            <span className="text-[18px] font-extrabold text-white">QR</span>
          )}
        </div>
        <div className="flex flex-col items-center gap-1.5 text-center">
          <h1 className="text-[18px] font-extrabold text-gray-900">{title}</h1>
          <p className="text-[13px] font-medium leading-relaxed text-gray-500">{message}</p>
          {verifiedAt && (
            <p className="mt-1 text-[11px] font-semibold text-gray-400">
              인증 시각: {new Date(verifiedAt).toLocaleTimeString('ko-KR')}
            </p>
          )}
        </div>
        {actionLabel && onAction && (
          <button
            onClick={onAction}
            className="w-full rounded-xl bg-primary-500 py-3 text-[14px] font-bold text-white transition-colors hover:bg-primary-600"
          >
            {actionLabel}
          </button>
        )}
      </motion.div>
    </div>
  )
}
