import { useState } from 'react'
import { useParams, useNavigate, useLocation } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Link2, Check, ChevronLeft } from 'lucide-react'
import { participationApi } from '@/api/participation'
import { recordApi } from '@/api/record'
import { raidApi } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import type { Raid, ShareResponse } from '@/types'

interface LocationState {
  pointsEarned?: number
  isGuest?: boolean
}

declare global {
  interface Window {
    Kakao?: {
      isInitialized: () => boolean
      init: (key: string) => void
      Share: {
        sendDefault: (payload: Record<string, unknown>) => void
      }
    }
  }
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
    <div className="flex-1 rounded-2xl border border-gray-100 bg-white py-4 text-center shadow-card">
      <p className={`text-[22px] font-extrabold leading-none ${color}`}>{value}</p>
      <p className="mt-1.5 text-[10px] font-bold text-gray-400">{label}</p>
    </div>
  )
}

export default function QrSharePage() {
  const { participationId } = useParams<{ participationId: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const state = location.state as LocationState | null

  const user = useAuthStore((s) => s.user)
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const [copied, setCopied] = useState(false)

  const { data: shareCard } = useQuery<ShareResponse>({
    queryKey: ['participation', participationId, 'share-card'],
    queryFn: () => recordApi.getShareCard(participationId!).then((r) => r.data),
    enabled: !!participationId,
  })

  const { data: participation } = useQuery({
    queryKey: ['participation', participationId, 'detail'],
    queryFn: () => participationApi.getById(participationId!).then((r) => r.data),
    enabled: !!participationId,
  })

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', participation?.raidId],
    queryFn: () => raidApi.getDetail(participation!.raidId).then((r) => r.data),
    enabled: !!participation?.raidId,
  })

  const resolvedGuest = state?.isGuest ?? (participation ? participation.actorStateAtCreation === 'GUEST' : !isLoggedIn)
  const pointsEarned = state?.pointsEarned ?? 0

  const stats = {
    collectedCount: shareCard?.raidStats.collectedCount ?? raid?.collectedCount ?? 0,
    participantCount: shareCard?.raidStats.participantCount ?? raid?.participantCount ?? 0,
    turtlesSaved: shareCard?.raidStats.turtlesSaved ?? raid?.collectedCount ?? 0,
  }

  const motivationMsg =
    shareCard?.motivationMessage
    ?? (stats.turtlesSaved > 0
      ? `오늘 거북이가 바다거북이 ${stats.turtlesSaved.toLocaleString()}마리를 지켰어요 🐢`
      : '환경을 지켜주셔서 감사해요 🐢')

  const copyText = shareCard?.copyText ?? `${shareCard?.shareTitle ?? 'EchoTurtle 클린업'} ${window.location.href}`
  const nickname = resolvedGuest ? '익명 참여자' : (user?.nickname ?? '참여자')

  async function loadKakaoSdk() {
    const kakaoKey = import.meta.env.VITE_KAKAO_JAVASCRIPT_KEY as string | undefined
    if (!kakaoKey) return null
    if (window.Kakao?.isInitialized()) return window.Kakao

    await new Promise<void>((resolve, reject) => {
      const existing = document.querySelector<HTMLScriptElement>('script[data-kakao-sdk="true"]')
      if (existing) {
        existing.addEventListener('load', () => resolve(), { once: true })
        existing.addEventListener('error', () => reject(new Error('KAKAO_SDK_LOAD_FAILED')), { once: true })
        return
      }

      const script = document.createElement('script')
      script.src = 'https://developers.kakao.com/sdk/js/kakao.min.js'
      script.async = true
      script.dataset.kakaoSdk = 'true'
      script.onload = () => resolve()
      script.onerror = () => reject(new Error('KAKAO_SDK_LOAD_FAILED'))
      document.head.appendChild(script)
    })

    if (!window.Kakao) return null
    if (!window.Kakao.isInitialized()) {
      window.Kakao.init(kakaoKey)
    }
    return window.Kakao
  }

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(copyText)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // noop
    }
  }

  async function handleShare(platform: 'instagram' | 'kakao' | 'native') {
    if (platform === 'native') {
      if (navigator.share) {
        try {
          await navigator.share({
            title: shareCard?.shareTitle ?? '오늘 EchoTurtle 클린업에 참여했어요! 🐢',
            text: shareCard?.shareText ?? '환경 지킴 캠페인에 동참했어요.',
            url: window.location.href,
          })
        } catch {
          // user cancelled
        }
      } else {
        await handleCopy()
      }
      return
    }

    if (platform === 'instagram') {
      window.location.href = 'instagram://story-camera'
      return
    }

    if (platform === 'kakao') {
      try {
        const kakao = await loadKakaoSdk()
        if (!kakao) {
          await handleCopy()
          return
        }

        kakao.Share.sendDefault({
          objectType: 'feed',
          content: {
            title: raid?.title ?? shareCard?.shareTitle ?? 'EchoTurtle 클린업',
            description: shareCard?.shareText ?? motivationMsg,
            imageUrl: shareCard?.shareImageUrl
              ? new URL(shareCard.shareImageUrl, window.location.origin).toString()
              : `${window.location.origin}/favicon.ico`,
            link: {
              mobileWebUrl: window.location.href,
              webUrl: window.location.href,
            },
          },
          buttons: [
            {
              title: '공유 페이지 보기',
              link: {
                mobileWebUrl: window.location.href,
                webUrl: window.location.href,
              },
            },
          ],
        })
      } catch {
        await handleCopy()
      }
    }
  }

  return (
    <div className="flex min-h-full flex-col bg-gray-50">
      <header className="sticky top-0 z-10 flex h-14 items-center border-b border-gray-100 bg-white/80 px-4 backdrop-blur">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <p className="text-[15px] font-extrabold text-gray-900">참여 인증 공유</p>
      </header>

      <div className="flex-1 overflow-y-auto pb-8">
        <motion.div
          initial={{ opacity: 0, scale: 1.04 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.5 }}
          className="relative flex flex-col items-center justify-center overflow-hidden px-6 py-10 text-center"
          style={{ background: 'linear-gradient(160deg, #0F6E56 0%, #1D9E75 50%, #3DBFA0 100%)' }}
        >
          <div className="absolute -right-10 -top-10 h-40 w-40 rounded-full bg-white/10" />
          <div className="absolute -bottom-8 -left-8 h-32 w-32 rounded-full bg-white/10" />

          <motion.div
            animate={{ y: [0, -8, 0] }}
            transition={{ duration: 2.5, repeat: Infinity, ease: 'easeInOut' }}
            className="relative z-10 mb-3 text-[64px]"
          >
            🐢
          </motion.div>
          <p className="relative z-10 mb-1 text-[13px] font-bold text-white/70">캠페인 참여 완료</p>
          <p className="relative z-10 text-[22px] font-extrabold leading-snug text-white">
            {raid?.title ?? shareCard?.shareTitle ?? '클린업 참여 인증'}
          </p>
          {raid?.location && (
            <p className="relative z-10 mt-1 text-[12px] font-semibold text-white/70">📍 {raid.location}</p>
          )}
        </motion.div>

        <div className="mt-4 space-y-4 px-4">
          <AnimatePresence>
            {!resolvedGuest && pointsEarned > 0 && (
              <motion.div
                initial={{ opacity: 0, scale: 0.85, y: -8 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                transition={{ type: 'spring', stiffness: 380, damping: 25 }}
                className="flex justify-center"
              >
                <div className="flex items-center gap-2 rounded-full bg-primary-500 px-5 py-2.5 text-white shadow-sm">
                  <span className="text-[15px] font-extrabold">+{pointsEarned}점 적립됐어요</span>
                  <span className="text-[18px]">🎉</span>
                </div>
              </motion.div>
            )}
          </AnimatePresence>

          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={0}>
            <p className="mb-2 px-1 text-[12px] font-bold text-gray-400">오늘의 클린업 성과</p>
            <div className="flex gap-2.5">
              <StatCard value={stats.collectedCount.toLocaleString()} label="수거 건수" color="text-primary-600" />
              <StatCard value={stats.participantCount.toLocaleString()} label="참여자 수" color="text-ocean-600" />
              <StatCard value={stats.turtlesSaved.toLocaleString()} label="거북이 지킴" color="text-amber-500" />
            </div>
          </motion.div>

          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={1}
            className="rounded-2xl border border-gray-100 bg-white p-5 shadow-card"
          >
            <div className="mb-4 flex items-center gap-3">
              <div className="flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-full border-2 border-primary-400 bg-mint-50">
                <TurtleIcon size={24} />
              </div>
              <div>
                <p className="text-[14px] font-extrabold text-gray-900">{nickname}</p>
                {raid && (
                  <p className="max-w-[200px] truncate text-[11px] font-semibold text-gray-400">{raid.title}</p>
                )}
              </div>
              <div className="ml-auto flex-shrink-0 rounded-full bg-primary-50 px-2.5 py-1 text-[10px] font-bold text-primary-700">
                ✓ 인증완료
              </div>
            </div>
            <div className="rounded-xl bg-mint-50 px-4 py-3">
              <p className="text-center text-[12px] font-semibold leading-relaxed text-turtle-eye">{motivationMsg}</p>
            </div>
          </motion.div>

          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={2}>
            <p className="mb-2 px-1 text-[12px] font-bold text-gray-400">참여 인증 공유하기</p>
            <div className="grid grid-cols-3 gap-2.5">
              <button
                onClick={() => handleShare('instagram')}
                className="flex flex-col items-center gap-2 rounded-2xl border border-gray-100 bg-white py-4 shadow-card transition-transform active:scale-[0.96]"
              >
                <span className="text-[28px]">📸</span>
                <span className="text-[11px] font-bold text-gray-600">인스타그램</span>
              </button>
              <button
                onClick={() => handleShare('kakao')}
                className="flex flex-col items-center gap-2 rounded-2xl border border-[#F0D800] bg-[#FEE500] py-4 shadow-card transition-transform active:scale-[0.96]"
              >
                <span className="text-[28px]">💬</span>
                <span className="text-[11px] font-bold text-[#3A1D1D]">카카오톡</span>
              </button>
              <button
                onClick={handleCopy}
                className="flex flex-col items-center gap-2 rounded-2xl border border-gray-100 bg-white py-4 shadow-card transition-transform active:scale-[0.96]"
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
                    <motion.span key="link" initial={{ scale: 0.5, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} exit={{ scale: 0.5, opacity: 0 }}>
                      <Link2 size={28} className="text-gray-500" />
                    </motion.span>
                  )}
                </AnimatePresence>
                <span className="text-[11px] font-bold text-gray-600">{copied ? '복사됨!' : '링크 복사'}</span>
              </button>
            </div>
          </motion.div>

          {resolvedGuest && (
            <motion.div
              variants={fadeUp}
              initial="hidden"
              animate="visible"
              custom={3}
              className="rounded-2xl border border-primary-100 bg-white p-5 text-center shadow-card"
            >
              <motion.div
                animate={{ y: [0, -5, 0] }}
                transition={{ duration: 2, repeat: Infinity, ease: 'easeInOut' }}
                className="mb-2 text-[36px]"
              >
                🐢
              </motion.div>
              <p className="mb-1 text-[15px] font-extrabold text-gray-900">내 거북이도 키워보세요!</p>
              <p className="mb-4 text-[12px] font-semibold leading-relaxed text-gray-400">
                로그인하면 포인트가 쌓이고
                <br />
                나만의 거북이가 성장해요
              </p>
              <div className="flex gap-2.5">
                <button
                  onClick={() => navigate(ROUTES.LOGIN)}
                  className="flex-1 rounded-xl bg-primary-500 py-3 text-[13px] font-extrabold text-white shadow-sm transition-transform active:scale-[0.97]"
                >
                  카카오로 로그인
                </button>
                <button
                  onClick={() => navigate(ROUTES.LOGIN)}
                  className="flex-1 rounded-xl bg-gray-100 py-3 text-[13px] font-bold text-gray-700 transition-transform active:scale-[0.97]"
                >
                  구글로 로그인
                </button>
              </div>
            </motion.div>
          )}

          <motion.button
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={resolvedGuest ? 4 : 3}
            whileTap={{ scale: 0.97 }}
            onClick={() => navigate(ROUTES.HOME, { replace: true })}
            className="w-full rounded-xl border border-gray-200 bg-white py-4 text-[14px] font-bold text-gray-500 shadow-card transition-transform active:scale-[0.97]"
          >
            홈으로 돌아가기
          </motion.button>
        </div>
      </div>

      <AnimatePresence>
        {copied && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-6 left-0 right-0 z-50 mx-auto flex w-fit items-center gap-2 rounded-full bg-gray-800 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Check size={15} className="text-primary-400" />
            링크가 복사됐어요
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
