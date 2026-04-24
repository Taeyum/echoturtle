import { useNavigate } from 'react-router-dom'
import { motion } from 'framer-motion'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'

const KAKAO_CLIENT_ID = import.meta.env.VITE_KAKAO_CLIENT_ID || ''
const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID || ''
const REDIRECT_URI = `${window.location.origin}/login`

export default function SignupPage() {
  const navigate = useNavigate()

  function handleKakaoSignup() {
    const url = `https://kauth.kakao.com/oauth/authorize?client_id=${KAKAO_CLIENT_ID}&redirect_uri=${REDIRECT_URI}&response_type=code&state=kakao`
    window.location.href = url
  }

  function handleGoogleSignup() {
    const url = `https://accounts.google.com/o/oauth2/v2/auth?client_id=${GOOGLE_CLIENT_ID}&redirect_uri=${REDIRECT_URI}&response_type=code&scope=email%20profile&state=google`
    window.location.href = url
  }

  return (
    <div className="flex flex-col h-full bg-white">
      <div className="flex items-center px-4 pt-4">
        <button
          onClick={() => navigate(ROUTES.LOGIN)}
          className="text-gray-400 hover:text-gray-600 transition-colors text-sm font-bold"
        >
          ← 로그인으로
        </button>
      </div>

      <div className="flex-1 px-6 pt-8 pb-8 overflow-y-auto">
        <motion.div
          initial={{ opacity: 0, y: 24, filter: 'blur(4px)' }}
          animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
          transition={{ duration: 0.45, ease: 'easeOut' }}
          className="text-center mb-8"
        >
          <div className="flex justify-center mb-3">
            <TurtleIcon size={56} />
          </div>
          <h1 className="text-[26px] font-extrabold text-gray-900 leading-tight">
            가입하고 나만의 거북이를
            <br />
            키워보세요
          </h1>
          <p className="text-[13px] font-medium text-gray-400 mt-2 leading-relaxed">
            EchoTurtle 회원이 되면 활동이 포인트로 쌓이고
            <br />
            거북이가 함께 성장해요
          </p>
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 24, filter: 'blur(4px)' }}
          animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
          transition={{ delay: 0.1, duration: 0.45, ease: 'easeOut' }}
          className="space-y-3 mb-8"
        >
          <div className="rounded-2xl border border-primary-100 bg-primary-50 p-4">
            <p className="text-[12px] font-extrabold text-primary-700 mb-1">🐢 내 거북이 성장</p>
            <p className="text-[12px] font-semibold text-primary-600/80">
              활동할수록 레벨이 오르고 뱃지를 모을 수 있어요
            </p>
          </div>
          <div className="rounded-2xl border border-ocean-100 bg-ocean-50 p-4">
            <p className="text-[12px] font-extrabold text-ocean-700 mb-1">🎯 레이드 참여 관리</p>
            <p className="text-[12px] font-semibold text-ocean-600/80">
              참여 신청, 인증 이력, 공유까지 한 번에 확인해요
            </p>
          </div>
          <div className="rounded-2xl border border-amber-100 bg-amber-50 p-4">
            <p className="text-[12px] font-extrabold text-amber-700 mb-1">✨ 포인트 적립</p>
            <p className="text-[12px] font-semibold text-amber-700/80">
              사진 업로드와 QR 인증으로 포인트를 쌓아 랭킹에 도전해요
            </p>
          </div>
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 24, filter: 'blur(4px)' }}
          animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
          transition={{ delay: 0.2, duration: 0.45, ease: 'easeOut' }}
          className="space-y-3"
        >
          <button
            onClick={handleKakaoSignup}
            className="w-full flex items-center justify-center gap-3 py-4 rounded-2xl text-[15px] font-bold"
            style={{ backgroundColor: '#FEE500', color: '#191919' }}
          >
            <svg width="20" height="20" viewBox="0 0 20 20" fill="none">
              <path
                d="M10 3C5.58 3 2 5.76 2 9.15c0 2.14 1.4 4.02 3.5 5.12l-.9 3.28c-.08.28.25.5.49.34l3.9-2.56c.32.04.66.07 1.01.07 4.42 0 8-2.76 8-6.15C18 5.76 14.42 3 10 3z"
                fill="#191919"
              />
            </svg>
            카카오로 회원가입
          </button>

          <button
            onClick={handleGoogleSignup}
            className="w-full flex items-center justify-center gap-3 py-4 rounded-2xl text-[15px] font-bold bg-white border border-gray-200 text-gray-700 hover:bg-gray-50 transition-colors"
          >
            <svg width="20" height="20" viewBox="0 0 20 20">
              <path d="M19.6 10.23c0-.68-.06-1.36-.18-2.02H10v3.84h5.38a4.6 4.6 0 01-2 3.02v2.5h3.24c1.89-1.74 2.98-4.3 2.98-7.34z" fill="#4285F4" />
              <path d="M10 20c2.7 0 4.96-.9 6.62-2.43l-3.24-2.5c-.9.6-2.04.95-3.38.95-2.6 0-4.8-1.76-5.58-4.12H1.08v2.58A9.99 9.99 0 0010 20z" fill="#34A853" />
              <path d="M4.42 11.9A6 6 0 014.1 10c0-.66.12-1.3.32-1.9V5.52H1.08A9.99 9.99 0 000 10c0 1.6.38 3.12 1.08 4.48l3.34-2.58z" fill="#FBBC05" />
              <path d="M10 3.98a5.42 5.42 0 013.84 1.5l2.88-2.88A9.64 9.64 0 0010 0 9.99 9.99 0 001.08 5.52l3.34 2.58C5.2 5.74 7.4 3.98 10 3.98z" fill="#EA4335" />
            </svg>
            Google로 회원가입
          </button>
        </motion.div>
      </div>
    </div>
  )
}

