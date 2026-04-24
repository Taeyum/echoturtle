import { useState, useEffect } from 'react'
import { useParams, useNavigate, useLocation } from 'react-router-dom'
import { useQuery, useMutation } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Link2, Check, ChevronLeft } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import type { Raid, ShareResponse } from '@/types'

interface LocationState {
  pointsEarned?: number
  isGuest?: boolean
}

const fadeUp = {
  hidden: { opacity: 0, y: 18 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.45 },
  }),
}

function StatCard({ value, label, color = 'text-gray-900' }: { value: number | string; label: string; color?: string }) {
  return (
    <div className="flex-1 bg-white rounded-2xl py-4 text-center border border-gray-100 shadow-card">
      <p className={`text-[22px] font-extrabold leading-none ${color}`}>{value}</p>
      <p className="text-[10px] font-bold text-gray-400 mt-1.5">{label}</p>
    </div>
  )
}

export default function QrSharePage() {
  const { raidId } = useParams<{ raidId: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const state = location.state as LocationState | null

  const user = useAuthStore((s) => s.user)
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())

  const isGuest = state?.isGuest ?? !isLoggedIn
  const pointsEarned = state?.pointsEarned ?? 0

  const [copied, setCopied] = useState(false)

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', raidId],
    queryFn: () => raidApi.getDetail(raidId!).then((r) => r.data),
    enabled: !!raidId,
  })

  const shareMutation = useMutation({
    mutationFn: () => raidApi.shareRaid(raidId!),
  })

  useEffect(() => {
    if (raidId) shareMutation.mutate()
    // 마운트 시 1회만 호출
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [raidId])

  const shareData: ShareResponse | null = shareMutation.data?.data ?? null

  const stats = shareData?.raidStats ?? {
    collectedCount: raid?.collectedCount ?? 0,
    participantCount: raid?.participantCount ?? 0,
    turtlesSaved: raid?.collectedCount ?? 0,
  }
  const motivationMsg = shareData?.motivationMessage
    ?? (stats.turtlesSaved > 0 ? `오늘 거북이가 바다거북 ${stats.turtlesSaved.toLocaleString()}마리를 지켰어요 🐢` : '환경을 지켜주셔서 감사해요 🐢')
  const copyText = shareData?.copyText ?? `오늘 EchoTurtle 클린업에 참여했어요! 🐢 ${window.location.href}`

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(copyText)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // fallback
    }
  }

  async function handleShare(platform: 'instagram' | 'kakao' | 'native') {
    if (platform === 'native') {
      if (navigator.share) {
        try {
          await navigator.share({
            title: shareData?.shareTitle ?? '오늘 EchoTurtle 클린업에 참여했어요! 🐢',
            text: shareData?.shareText ?? '환경 지킴 캠페인에 동참했어요.',
            url: window.location.href,
          })
        } catch { /* user cancelled */ }
      } else {
        handleCopy()
      }
      return
    }
    if (platform === 'instagram') {
      // 모바일 인스타그램 딥링크 (스토리 카메라)
      window.location.href = 'instagram://story-camera'
      return
    }
    if (platform === 'kakao') {
      window.location.href = 'kakaotalk://share'
    }
  }

  const nickname = isGuest ? '익명 참여자' : (user?.nickname ?? '참여자')

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      {/* Header */}
      <header className="flex items-center h-14 px-4 bg-white/80 backdrop-blur border-b border-gray-100 sticky top-0 z-10">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <p className="text-[15px] font-extrabold text-gray-900">참여 인증 공유</p>
      </header>

      <div className="flex-1 overflow-y-auto pb-8">
        {/* Banner */}
        <motion.div
          initial={{ opacity: 0, scale: 1.04 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.5 }}
          className="relative overflow-hidden flex flex-col items-center justify-center py-10 px-6 text-center"
          style={{ background: 'linear-gradient(160deg, #0F6E56 0%, #1D9E75 50%, #3DBFA0 100%)' }}
        >
          {/* deco circles */}
          <div className="absolute -top-10 -right-10 w-40 h-40 rounded-full bg-white/10" />
          <div className="absolute -bottom-8 -left-8 w-32 h-32 rounded-full bg-white/10" />

          <motion.div
            animate={{ y: [0, -8, 0] }}
            transition={{ duration: 2.5, repeat: Infinity, ease: 'easeInOut' }}
            className="text-[64px] mb-3 relative z-10"
          >
            🐢
          </motion.div>
          <p className="text-[13px] font-bold text-white/70 mb-1 relative z-10">캠페인 참여 완료</p>
          <p className="text-[22px] font-extrabold text-white leading-snug relative z-10">
            {raid?.title ?? '클린업 참여 인증'}
          </p>
          {raid?.location && (
            <p className="text-[12px] font-semibold text-white/70 mt-1 relative z-10">
              📍 {raid.location}
            </p>
          )}
        </motion.div>

        <div className="px-4 space-y-4 mt-4">
          {/* 포인트 배지 (로그인 사용자만) */}
          <AnimatePresence>
            {!isGuest && pointsEarned > 0 && (
              <motion.div
                initial={{ opacity: 0, scale: 0.85, y: -8 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                transition={{ type: 'spring', stiffness: 380, damping: 25 }}
                className="flex justify-center"
              >
                <div className="flex items-center gap-2 bg-primary-500 text-white px-5 py-2.5 rounded-full shadow-sm">
                  <span className="text-[15px] font-extrabold">+{pointsEarned}점 적립됐어요</span>
                  <span className="text-[18px]">🎉</span>
                </div>
              </motion.div>
            )}
          </AnimatePresence>

          {/* 통계 카드 */}
          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={0}>
            <p className="text-[12px] font-bold text-gray-400 mb-2 px-1">오늘의 클린업 성과</p>
            <div className="flex gap-2.5">
              <StatCard value={stats.collectedCount.toLocaleString()} label="수거 건수" color="text-primary-600" />
              <StatCard value={stats.participantCount.toLocaleString()} label="참여자 수" color="text-ocean-600" />
              <StatCard value={stats.turtlesSaved.toLocaleString()} label="거북이 지킴" color="text-amber-500" />
            </div>
          </motion.div>

          {/* 나의 참여 인증 카드 */}
          <motion.div
            variants={fadeUp} initial="hidden" animate="visible" custom={1}
            className="bg-white rounded-2xl border border-gray-100 shadow-card p-5"
          >
            <div className="flex items-center gap-3 mb-4">
              <div className="w-11 h-11 rounded-full bg-mint-50 border-2 border-primary-400 flex items-center justify-center flex-shrink-0">
                <TurtleIcon size={24} />
              </div>
              <div>
                <p className="text-[14px] font-extrabold text-gray-900">{nickname}</p>
                {raid && (
                  <p className="text-[11px] font-semibold text-gray-400 truncate max-w-[200px]">
                    {raid.title}
                  </p>
                )}
              </div>
              <div className="ml-auto bg-primary-50 text-primary-700 text-[10px] font-bold px-2.5 py-1 rounded-full flex-shrink-0">
                ✓ 인증완료
              </div>
            </div>
            <div className="bg-mint-50 rounded-xl px-4 py-3">
              <p className="text-[12px] font-semibold text-turtle-eye leading-relaxed text-center">
                {motivationMsg}
              </p>
            </div>
          </motion.div>

          {/* SNS 공유 버튼 */}
          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={2}>
            <p className="text-[12px] font-bold text-gray-400 mb-2 px-1">참여 인증 공유하기</p>
            <div className="grid grid-cols-3 gap-2.5">
              <button
                onClick={() => handleShare('instagram')}
                className="flex flex-col items-center gap-2 py-4 rounded-2xl bg-white border border-gray-100 shadow-card active:scale-[0.96] transition-transform"
              >
                <span className="text-[28px]">📸</span>
                <span className="text-[11px] font-bold text-gray-600">인스타그램</span>
              </button>
              <button
                onClick={() => handleShare('kakao')}
                className="flex flex-col items-center gap-2 py-4 rounded-2xl bg-[#FEE500] border border-[#F0D800] shadow-card active:scale-[0.96] transition-transform"
              >
                <span className="text-[28px]">💬</span>
                <span className="text-[11px] font-bold text-[#3A1D1D]">카카오톡</span>
              </button>
              <button
                onClick={handleCopy}
                className="flex flex-col items-center gap-2 py-4 rounded-2xl bg-white border border-gray-100 shadow-card active:scale-[0.96] transition-transform"
              >
                <AnimatePresence mode="wait">
                  {copied ? (
                    <motion.span
                      key="check"
                      initial={{ scale: 0.5, opacity: 0 }}
                      animate={{ scale: 1, opacity: 1 }}
                      exit={{ scale: 0.5, opacity: 0 }}
                      className="text-[28px]"
                    >
                      ✅
                    </motion.span>
                  ) : (
                    <motion.span
                      key="link"
                      initial={{ scale: 0.5, opacity: 0 }}
                      animate={{ scale: 1, opacity: 1 }}
                      exit={{ scale: 0.5, opacity: 0 }}
                    >
                      <Link2 size={28} className="text-gray-500" />
                    </motion.span>
                  )}
                </AnimatePresence>
                <span className="text-[11px] font-bold text-gray-600">
                  {copied ? '복사됨!' : '링크 복사'}
                </span>
              </button>
            </div>
          </motion.div>

          {/* 비회원 로그인 유도 카드 */}
          {isGuest && (
            <motion.div
              variants={fadeUp} initial="hidden" animate="visible" custom={3}
              className="bg-white rounded-2xl border border-primary-100 shadow-card p-5 text-center"
            >
              <motion.div
                animate={{ y: [0, -5, 0] }}
                transition={{ duration: 2, repeat: Infinity, ease: 'easeInOut' }}
                className="text-[36px] mb-2"
              >
                🐢
              </motion.div>
              <p className="text-[15px] font-extrabold text-gray-900 mb-1">내 거북이도 키워보세요!</p>
              <p className="text-[12px] font-semibold text-gray-400 mb-4 leading-relaxed">
                로그인하면 포인트가 쌓이고<br />나만의 거북이가 성장해요
              </p>
              <div className="flex gap-2.5">
                <button
                  onClick={() => navigate(ROUTES.LOGIN)}
                  className="flex-1 py-3 rounded-xl bg-primary-500 text-white text-[13px] font-extrabold shadow-sm active:scale-[0.97] transition-transform"
                >
                  카카오로 로그인
                </button>
                <button
                  onClick={() => navigate(ROUTES.LOGIN)}
                  className="flex-1 py-3 rounded-xl bg-gray-100 text-gray-700 text-[13px] font-bold active:scale-[0.97] transition-transform"
                >
                  구글로 로그인
                </button>
              </div>
            </motion.div>
          )}

          {/* 홈으로 버튼 */}
          <motion.button
            variants={fadeUp} initial="hidden" animate="visible" custom={isGuest ? 4 : 3}
            whileTap={{ scale: 0.97 }}
            onClick={() => navigate(ROUTES.HOME, { replace: true })}
            className="w-full py-4 rounded-xl bg-white border border-gray-200 text-[14px] font-bold text-gray-500 shadow-card active:scale-[0.97] transition-transform"
          >
            홈으로 돌아가기
          </motion.button>
        </div>
      </div>

      {/* 복사 완료 토스트 */}
      <AnimatePresence>
        {copied && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-6 left-0 right-0 mx-auto w-fit z-50 bg-gray-800 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2"
          >
            <Check size={15} className="text-primary-400" />
            링크가 복사됐어요
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

