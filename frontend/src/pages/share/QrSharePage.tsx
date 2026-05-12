import { useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { CalendarDays, Check, ChevronLeft, Link2, MapPin, MessageCircle } from 'lucide-react'
import { participationApi } from '@/api/participation'
import { recordApi } from '@/api/record'
import { raidApi } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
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

const DEFAULT_SHARE_IMAGE = '/favicon.png'

const fadeUp = {
  hidden: { opacity: 0, y: 18 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.45 },
  }),
}

function absoluteUrl(pathOrUrl: string) {
  return new URL(pathOrUrl, window.location.origin).toString()
}

function shareUrl(participationId?: string) {
  return participationId ? `${window.location.origin}/share/${participationId}` : window.location.href
}

function raidDetailUrl(raidId?: string) {
  return raidId ? `${window.location.origin}${buildRoute.raidDetail(raidId)}` : window.location.href
}

function formatParticipationDate(value?: string | null) {
  if (!value) return '참여 인증 완료'
  return new Date(value).toLocaleString('ko-KR', {
    month: 'long',
    day: 'numeric',
    weekday: 'short',
    hour: '2-digit',
    minute: '2-digit',
  })
}

async function loadKakaoSdk() {
  const kakaoKey = (import.meta.env.VITE_KAKAO_JAVASCRIPT_KEY || import.meta.env.VITE_KAKAO_MAP_KEY) as string | undefined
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
  if (!window.Kakao.isInitialized()) window.Kakao.init(kakaoKey)
  return window.Kakao
}

export default function QrSharePage() {
  const { participationId } = useParams<{ participationId: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const state = location.state as LocationState | null

  const user = useAuthStore((s) => s.user)
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const [copied, setCopied] = useState(false)
  const [sharingKakao, setSharingKakao] = useState(false)
  const isDevPreview = import.meta.env.DEV && participationId === 'dev-preview'

  const { data: shareCard } = useQuery<ShareResponse>({
    queryKey: ['participation', participationId, 'share-card'],
    queryFn: () => recordApi.getShareCard(participationId!).then((r) => r.data),
    enabled: !!participationId && !isDevPreview,
  })

  const { data: participation } = useQuery({
    queryKey: ['participation', participationId, 'detail'],
    queryFn: () => participationApi.getById(participationId!).then((r) => r.data),
    enabled: !!participationId && !isDevPreview,
  })

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', participation?.raidId],
    queryFn: () => raidApi.getDetail(participation!.raidId).then((r) => r.data),
    enabled: !!participation?.raidId,
  })

  const previewShareCard: ShareResponse | null = isDevPreview
    ? {
      participationId: 'dev-preview',
      raidId: 'dev-raid',
      shareTitle: '광주천 에코 플로깅',
      shareText: '5월 12일 화요일 오후 2:00, 광주천 에코 플로깅에 참여 완료했어요.',
      shareImageUrl: null,
      raidStats: {
        collectedCount: 0,
        participantCount: 0,
        turtlesSaved: 0,
      },
      motivationMessage: '깨끗한 동네를 위한 작은 실천에 함께했어요.',
      copyText: `광주천 에코 플로깅 참여 인증 ${shareUrl('dev-preview')}`,
    }
    : null

  const displayShareCard = shareCard ?? previewShareCard
  const resolvedGuest = state?.isGuest ?? (participation ? participation.actorStateAtCreation === 'GUEST' : !isLoggedIn)
  const pointsEarned = state?.pointsEarned ?? 0
  const url = raidDetailUrl(displayShareCard?.raidId ?? participation?.raidId)
  const title = displayShareCard?.shareTitle ?? raid?.title ?? '에코 플로깅 참여 인증'
  const locationName = raid?.location || (isDevPreview ? '광주천' : '에코터틀 플로깅 현장')
  const certifiedAt = formatParticipationDate(participation?.verifiedAt ?? participation?.completedAt ?? (isDevPreview ? '2026-05-12T14:00:00+09:00' : null))
  const nickname = resolvedGuest ? '게스트 참여자' : (user?.nickname ?? '참여자')
  const description = displayShareCard?.shareText ?? `${certifiedAt}, ${locationName}에서 플로깅 참여를 완료했어요.`
  const motivationMsg = displayShareCard?.motivationMessage ?? '깨끗한 동네를 위한 작은 실천에 함께했어요.'
  const imageUrl = absoluteUrl(displayShareCard?.shareImageUrl || DEFAULT_SHARE_IMAGE)
  const copyText = `${displayShareCard?.copyText ?? `${title} 참여 인증`}\n${url}`

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(copyText)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // noop
    }
  }

  async function handleKakaoShare() {
    setSharingKakao(true)
    try {
      const kakao = await loadKakaoSdk()
      if (!kakao) {
        await handleCopy()
        return
      }

      kakao.Share.sendDefault({
        objectType: 'feed',
        content: {
          title: `${title} 참여 완료`,
          description,
          imageUrl,
          link: {
            mobileWebUrl: url,
            webUrl: url,
          },
        },
        itemContent: {
          profileText: 'EchoTurtle',
          titleImageUrl: imageUrl,
          titleImageText: '플로깅 참여 인증',
          items: [
            { item: '일시', itemOp: certifiedAt },
            { item: '장소', itemOp: locationName },
            { item: '상태', itemOp: '참여 완료' },
          ],
        },
        buttons: [
          {
            title: '플로깅 보러가기',
            link: {
              mobileWebUrl: url,
              webUrl: url,
            },
          },
        ],
      })
    } catch {
      await handleCopy()
    } finally {
      setSharingKakao(false)
    }
  }

  return (
    <div className="flex min-h-full flex-col bg-gray-50">
      <header className="sticky top-0 z-10 flex h-14 items-center border-b border-gray-100 bg-white/80 px-4 backdrop-blur">
        <button type="button" onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <p className="text-[15px] font-extrabold text-gray-900">플로깅 인증 공유</p>
      </header>

      <div className="flex-1 overflow-y-auto pb-8">
        <motion.section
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
            className="relative z-10 mb-3 flex h-20 w-20 items-center justify-center rounded-full bg-white/18 ring-1 ring-white/35"
          >
            <TurtleIcon size={56} />
          </motion.div>
          <p className="relative z-10 mb-1 text-[13px] font-bold text-white/70">참여 인증 완료</p>
          <p className="relative z-10 text-[22px] font-extrabold leading-snug text-white">{title}</p>
          <p className="relative z-10 mt-2 text-[12px] font-semibold text-white/75">{description}</p>
        </motion.section>

        <div className="mt-4 space-y-4 px-4">
          <AnimatePresence>
            {!resolvedGuest && pointsEarned > 0 && (
              <motion.div
                initial={{ opacity: 0, scale: 0.85, y: -8 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                transition={{ type: 'spring', stiffness: 380, damping: 25 }}
                className="flex justify-center"
              >
                <div className="rounded-full bg-primary-500 px-5 py-2.5 text-[15px] font-extrabold text-white shadow-sm">
                  +{pointsEarned}P 획득
                </div>
              </motion.div>
            )}
          </AnimatePresence>

          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={0}
            className="rounded-2xl border border-gray-100 bg-white p-5 shadow-card"
          >
            <div className="mb-4 flex items-center gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full border-2 border-primary-400 bg-mint-50">
                <TurtleIcon size={24} />
              </div>
              <div className="min-w-0">
                <p className="text-[14px] font-extrabold text-gray-900">{nickname}</p>
                <p className="truncate text-[11px] font-semibold text-gray-400">{title}</p>
              </div>
              <div className="ml-auto shrink-0 rounded-full bg-primary-50 px-2.5 py-1 text-[10px] font-bold text-primary-700">
                참여 완료
              </div>
            </div>
            <div className="space-y-2 rounded-xl bg-mint-50 px-4 py-3">
              <p className="flex items-center gap-2 text-[12px] font-bold text-turtle-eye">
                <CalendarDays size={14} />
                {certifiedAt}
              </p>
              <p className="flex items-center gap-2 text-[12px] font-bold text-turtle-eye">
                <MapPin size={14} />
                {locationName}
              </p>
            </div>
            <p className="mt-3 text-center text-[12px] font-semibold leading-relaxed text-slate-500">{motivationMsg}</p>
          </motion.div>

          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={1}>
            <p className="mb-2 px-1 text-[12px] font-bold text-gray-400">공유하기</p>
            <div className="grid grid-cols-2 gap-2.5">
              <button
                type="button"
                onClick={handleKakaoShare}
                disabled={sharingKakao}
                className="flex flex-col items-center gap-2 rounded-2xl border border-[#F0D800] bg-[#FEE500] py-4 shadow-card transition-transform active:scale-[0.96] disabled:opacity-60"
              >
                <MessageCircle size={28} className="text-[#3A1D1D]" />
                <span className="text-[11px] font-bold text-[#3A1D1D]">
                  {sharingKakao ? '공유 준비 중' : '카카오톡 공유'}
                </span>
              </button>
              <button
                type="button"
                onClick={handleCopy}
                className="flex flex-col items-center gap-2 rounded-2xl border border-gray-100 bg-white py-4 shadow-card transition-transform active:scale-[0.96]"
              >
                {copied ? <Check size={28} className="text-primary-500" /> : <Link2 size={28} className="text-gray-500" />}
                <span className="text-[11px] font-bold text-gray-600">{copied ? '복사 완료' : '링크 복사'}</span>
              </button>
            </div>
          </motion.div>

          {resolvedGuest && (
            <motion.div
              variants={fadeUp}
              initial="hidden"
              animate="visible"
              custom={2}
              className="rounded-2xl border border-primary-100 bg-white p-5 text-center shadow-card"
            >
              <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-mint-50">
                <TurtleIcon size={28} />
              </div>
              <p className="mb-1 text-[15px] font-extrabold text-gray-900">내 거북이도 키워볼까요?</p>
              <p className="mb-4 text-[12px] font-semibold leading-relaxed text-gray-400">
                로그인하면 포인트와 뱃지를 모으고 내 플로깅 기록을 관리할 수 있어요.
              </p>
              <button
                type="button"
                onClick={() => navigate(ROUTES.LOGIN)}
                className="w-full rounded-xl bg-primary-500 py-3 text-[13px] font-extrabold text-white shadow-sm transition-transform active:scale-[0.97]"
              >
                로그인하러 가기
              </button>
            </motion.div>
          )}

          <motion.button
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={resolvedGuest ? 3 : 2}
            whileTap={{ scale: 0.97 }}
            type="button"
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
            링크가 복사됐어요.
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
