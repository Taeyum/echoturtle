import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { motion } from 'framer-motion'
import { ROUTES } from '@/constants/routes'
import { authApi } from '@/api/auth'
import { toAuthSession } from '@/api/mappers/authMapper'
import TurtleIcon from '@/components/common/TurtleIcon'
import { useAuthStore } from '@/stores/useAuthStore'
import { consumeOAuthState } from '@/utils/oauthState'
import { buildOAuthUrl, getOAuthRedirectUri } from '@/utils/oauthUrl'

/**
 * 로그인 성공 후 복귀할 안전한 path 를 반환한다.
 *
 * QR deep-link `/r/{raidId}/verify` 같이 외부 진입점에서 로그인 페이지로 우회한 경우
 * `?redirect=<path>` query 가 있다면 그 경로로 navigate. open-redirect 방지를 위해
 * 동일 origin 의 path (`/` 로 시작) 만 허용한다.
 */
function resolveRedirectTarget(raw: string | null): string | null {
  if (!raw) return null
  // path-only ("/..." or "/r/...") 만 허용. protocol/host 포함 시 거부
  if (!raw.startsWith('/') || raw.startsWith('//')) return null
  return raw
}

const OAUTH_REDIRECT_KEY = 'oauth_redirect_after_login'

/**
 * OAuth provider 로 떠나기 직전 redirect query 를 sessionStorage 에 보존한다.
 * 외부 OAuth 페이지를 거치며 `?redirect=...` query 가 손실되는 흐름에서도
 * callback 도착 시 원래 deep-link 로 복귀할 수 있도록 한다.
 */
function persistRedirectForOAuth(raw: string | null): void {
  const safe = resolveRedirectTarget(raw)
  if (safe) {
    sessionStorage.setItem(OAUTH_REDIRECT_KEY, safe)
  } else {
    sessionStorage.removeItem(OAUTH_REDIRECT_KEY)
  }
}

/**
 * OAuth 시작 시 보관한 redirect 를 consume 하여 반환한다.
 */
function consumeOAuthRedirect(): string | null {
  const raw = sessionStorage.getItem(OAUTH_REDIRECT_KEY)
  sessionStorage.removeItem(OAUTH_REDIRECT_KEY)
  return resolveRedirectTarget(raw)
}

const fadeUp = {
  hidden: { opacity: 0, y: 30, filter: 'blur(6px)' },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    filter: 'blur(0px)',
    transition: { delay: i * 0.12, duration: 0.6, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

export default function LoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const { setSession, setSignupStatus } = useAuthStore()
  const [isLoading, setIsLoading] = useState(() => !!searchParams.get('code'))
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const processedRef = useRef(false)

  // OAuth 콜백 처리
  useEffect(() => {
    const code = searchParams.get('code')
    if (!code || processedRef.current) return
    processedRef.current = true

    const provider = consumeOAuthState(searchParams.get('state'))
    if (!provider) {
      setErrorMessage('인증 정보가 만료되었거나 유효하지 않습니다. 다시 로그인해 주세요.')
      setIsLoading(false)
      return
    }

    setErrorMessage(null)
    setIsLoading(true)
    const callback = provider === 'google' ? authApi.googleCallback : authApi.kakaoCallback

    callback(code, getOAuthRedirectUri())
      .then((res) => {
        const session = toAuthSession(res.data)
        // OAuth state의 provider가 가장 신뢰할 수 있는 소스이므로 override
        setSession(session.accessToken, { ...session.user, socialProvider: provider })
        setSignupStatus(session.signupStatus)

        const needsNickname =
          session.isNewUser ||
          session.signupStatus === 'PROFILE_SETUP_REQUIRED' ||
          session.requiredActions.includes('SET_NICKNAME')

        if (needsNickname) {
          // 닉네임 설정이 끝난 뒤에도 deep-link 로 복귀하도록 보존된 redirect 는 유지
          navigate(ROUTES.SIGNUP_NICKNAME, { replace: true })
        } else {
          // QR deep-link 등에서 redirect query 를 들고 들어온 경우 안전한 path 로만 복귀
          const redirect =
            resolveRedirectTarget(searchParams.get('redirect')) ?? consumeOAuthRedirect()
          navigate(redirect ?? ROUTES.HOME, { replace: true })
        }
      })
      .catch(() => {
        setErrorMessage('로그인 처리에 실패했습니다. 잠시 후 다시 시도해 주세요.')
        setIsLoading(false)
      })
  }, [searchParams, navigate, setSession, setSignupStatus])

  function handleKakaoLogin() {
    setErrorMessage(null)
    persistRedirectForOAuth(searchParams.get('redirect'))
    window.location.href = buildOAuthUrl('kakao')
  }

  function handleGoogleLogin() {
    setErrorMessage(null)
    persistRedirectForOAuth(searchParams.get('redirect'))
    window.location.href = buildOAuthUrl('google')
  }

  // OAuth 콜백 처리 중
  if (isLoading) {
    return (
      <div className="flex flex-col items-center justify-center h-full bg-white gap-4">
        <motion.div
          animate={{ rotate: 360 }}
          transition={{ repeat: Infinity, duration: 1.5, ease: 'linear' }}
          className="w-10 h-10 border-3 border-gray-200 border-t-primary-500 rounded-full"
        />
        <p className="text-[14px] font-semibold text-gray-400">로그인 중...</p>
      </div>
    )
  }

  return (
    <div className="flex flex-col h-full bg-white">
      {/* Top — back */}
      <div className="flex items-center px-4 pt-4">
        <button
          onClick={() => navigate(ROUTES.HOME)}
          className="text-gray-400 hover:text-gray-600 transition-colors text-sm font-bold"
        >
          ← 홈으로
        </button>
      </div>

      {/* Center — branding + buttons */}
      <div className="flex-1 flex flex-col items-center justify-center px-6">
        {/* Logo area */}
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={0}
          className="flex flex-col items-center mb-12"
        >
          <motion.div
            className="mb-4"
            animate={{ y: [0, -6, 0] }}
            transition={{ duration: 3, repeat: Infinity, ease: 'easeInOut' }}
          >
            <TurtleIcon size={64} />
          </motion.div>
          <h1 className="mb-2 text-[28px] font-extrabold text-gray-900">
            Echo<span className="inline-block pr-1 text-primary-500">Turtle</span>
          </h1>
          <p className="text-[14px] font-medium text-gray-400 text-center leading-relaxed">
            바다를 지키는 작은 움직임,<br />지금 함께 시작해요
          </p>
        </motion.div>

        {/* Social login buttons */}
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="w-full flex flex-col gap-3"
        >
          {errorMessage && (
            <div className="rounded-xl border border-red-100 bg-red-50 px-4 py-3">
              <p className="text-[12px] font-semibold leading-relaxed text-red-600">
                {errorMessage}
              </p>
            </div>
          )}

          {/* Kakao */}
          <motion.button
            whileTap={{ scale: 0.97 }}
            onClick={handleKakaoLogin}
            className="w-full flex items-center justify-center gap-3 py-4 rounded-2xl text-[15px] font-bold transition-colors"
            style={{ backgroundColor: '#FEE500', color: '#191919' }}
          >
            <svg width="20" height="20" viewBox="0 0 20 20" fill="none">
              <path
                d="M10 3C5.58 3 2 5.76 2 9.15c0 2.14 1.4 4.02 3.5 5.12l-.9 3.28c-.08.28.25.5.49.34l3.9-2.56c.32.04.66.07 1.01.07 4.42 0 8-2.76 8-6.15C18 5.76 14.42 3 10 3z"
                fill="#191919"
              />
            </svg>
            카카오로 시작하기
          </motion.button>

          {/* Google */}
          <motion.button
            whileTap={{ scale: 0.97 }}
            onClick={handleGoogleLogin}
            className="w-full flex items-center justify-center gap-3 py-4 rounded-2xl text-[15px] font-bold bg-white border border-gray-200 text-gray-700 hover:bg-gray-50 transition-colors"
          >
            <svg width="20" height="20" viewBox="0 0 20 20">
              <path d="M19.6 10.23c0-.68-.06-1.36-.18-2.02H10v3.84h5.38a4.6 4.6 0 01-2 3.02v2.5h3.24c1.89-1.74 2.98-4.3 2.98-7.34z" fill="#4285F4" />
              <path d="M10 20c2.7 0 4.96-.9 6.62-2.43l-3.24-2.5c-.9.6-2.04.95-3.38.95-2.6 0-4.8-1.76-5.58-4.12H1.08v2.58A9.99 9.99 0 0010 20z" fill="#34A853" />
              <path d="M4.42 11.9A6 6 0 014.1 10c0-.66.12-1.3.32-1.9V5.52H1.08A9.99 9.99 0 000 10c0 1.6.38 3.12 1.08 4.48l3.34-2.58z" fill="#FBBC05" />
              <path d="M10 3.98a5.42 5.42 0 013.84 1.5l2.88-2.88A9.64 9.64 0 0010 0 9.99 9.99 0 001.08 5.52l3.34 2.58C5.2 5.74 7.4 3.98 10 3.98z" fill="#EA4335" />
            </svg>
            Google로 시작하기
          </motion.button>
        </motion.div>
      </div>

      {/* Bottom — terms */}
      <motion.div
        variants={fadeUp}
        initial="hidden"
        animate="visible"
        custom={2}
        className="px-6 pb-8 pt-4"
      >
        <p className="text-[11px] text-gray-300 text-center leading-relaxed">
          시작하면{' '}
          <span className="underline cursor-pointer">이용약관</span> 및{' '}
          <span className="underline cursor-pointer">개인정보처리방침</span>에
          동의하는 것으로 간주합니다.
        </p>
      </motion.div>
    </div>
  )
}

