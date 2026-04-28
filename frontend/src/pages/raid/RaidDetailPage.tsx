import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, MapPin, Check } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { useRaidParticipation } from '@/hooks/useRaidParticipation'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import ChatSheet from '@/components/modals/ChatSheet'
import type { Raid, VerifyResponse } from '@/types'
import backgroundPng from '@/assets/background.png'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.5 },
  }),
}

function formatTime(d: string) {
  return new Date(d).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', hour12: false })
}

function formatDate(d: string) {
  return new Date(d).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric' })
}

export default function RaidDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())

  const [showScanner, setShowScanner] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [applyDone, setApplyDone] = useState(false)
  const [showHostError, setShowHostError] = useState(false)

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', id],
    queryFn: async () => {
      try {
        const res = await raidApi.getDetail(id!)
        return res.data
      } catch (error) {
        const status = (error as { response?: { status?: number } }).response?.status
        if (status === 404) {
          const userRaidRes = await raidApi.getUserRaidDetail(id!)
          return userRaidRes.data
        }
        throw error
      }
    },
    enabled: !!id,
  })

  const participation = useRaidParticipation(id ?? '')
  const applyMutation = participation.apply

  if (!raid) {
    return (
      <div
        className="flex min-h-full flex-col animate-pulse bg-[#eef9f5]"
        style={{
          backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
          backgroundSize: 'cover',
          backgroundPosition: 'center top',
        }}
      >
        <div className="h-14 border-b border-white/35 bg-white/70" />
        <div className="px-4 pt-4">
          <div className="h-[200px] rounded-[30px] bg-white/55" />
        </div>
        <div className="space-y-3 px-4 py-4">
          <div className="h-24 rounded-[24px] bg-white/55" />
          <div className="h-32 rounded-[24px] bg-white/55" />
        </div>
      </div>
    )
  }

  const isActive = raid.status === 'ACTIVE'
  const isScheduled = raid.status === 'SCHEDULED'
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0

  let remainingLabel = ''
  if (isActive && raid.endsAt) {
    const diff = new Date(raid.endsAt).getTime() - Date.now()
    if (diff > 0) {
      const h = Math.floor(diff / 3600000)
      const m = Math.floor((diff % 3600000) / 60000)
      remainingLabel = h > 0 ? `${h}h ${m}m` : `${m}m`
    } else {
      remainingLabel = '곧 종료'
    }
  } else if (isScheduled) {
    const diff = Math.ceil((new Date(raid.scheduledAt).getTime() - Date.now()) / 86400000)
    remainingLabel = diff <= 0 ? '오늘' : `D-${diff}`
  }

  const timeStr =
    isActive && raid.startedAt
      ? `오늘 ${formatTime(raid.startedAt)}~${raid.endsAt ? formatTime(raid.endsAt) : ''}`
      : formatDate(raid.scheduledAt)

  function handleQR() {
    setShowScanner(true)
  }

  const currentUserId = useAuthStore((s) => s.user?.userId)

  function handleApply() {
    if (!isLoggedIn) {
      navigate(ROUTES.LOGIN)
      return
    }
    if (raid?.hostUserId && currentUserId && raid.hostUserId === currentUserId) {
      setShowHostError(true)
      return
    }
    applyMutation.mutate(undefined, {
      onSuccess: () => {
        setApplyDone(true)
        queryClient.invalidateQueries({ queryKey: ['raid', id] })
        queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      },
    })
  }

  function handleVerifySuccess(result: VerifyResponse) {
    setShowScanner(false)
    setVerifyResult(result)
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
  }

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/45 blur-3xl" />
        <div className="absolute left-[-48px] top-24 h-36 w-36 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-56px] top-44 h-44 w-44 rounded-full bg-sky-200/35 blur-3xl" />
      </div>

      <header className="relative z-10 flex h-14 items-center border-b border-white/35 bg-white/70 px-4 backdrop-blur-xl shadow-[0_8px_24px_rgba(15,23,42,0.06)]">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-slate-600" />
        </button>
        <div className="min-w-0 flex-1">
          <p className="truncate text-[15px] font-extrabold text-slate-900">{raid.title}</p>
        </div>
        <span
          className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${
            isActive ? 'bg-emerald-50 text-emerald-700' : isScheduled ? 'bg-sky-50 text-sky-700' : 'bg-slate-100 text-slate-500'
          }`}
        >
          {isActive ? '진행 중' : isScheduled ? '예정' : '종료'}
        </span>
      </header>

      <div className="relative z-10 flex-1 overflow-y-auto pb-24">
        <section className="px-4 pt-4">
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={0}
            className="relative overflow-hidden rounded-[30px] border border-white/45 p-5 shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl"
            style={{
              background:
                'linear-gradient(145deg, rgba(16,185,129,0.84), rgba(20,184,166,0.78), rgba(56,189,248,0.7))',
            }}
          >
            <div className="absolute inset-0 bg-[radial-gradient(circle_at_top,rgba(255,255,255,0.38),transparent_48%)]" />
            <div className="relative flex min-h-[190px] flex-col justify-between">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <span className="rounded-full bg-white/22 px-3 py-1 text-[11px] font-bold text-white">
                    {raid.raidType === 'OFFICIAL' ? '거북이 클린업' : '여러분 클린업'}
                  </span>
                </div>
                {remainingLabel && (
                  <span className="rounded-full bg-white/18 px-3 py-1 text-[11px] font-bold text-white/92">
                    {isActive ? `남은 시간 ${remainingLabel}` : `시작 ${remainingLabel}`}
                  </span>
                )}
              </div>

              <motion.span
                className="self-center text-[72px]"
                animate={{ y: [0, -6, 0] }}
                transition={{ duration: 3, repeat: Infinity, ease: 'easeInOut' }}
              >
                {raid.emoji ?? '🌿'}
              </motion.span>

              <div>
                <p className="text-[22px] font-black leading-[1.2] tracking-[-0.03em] text-white">{raid.title}</p>
                <p className="mt-2 text-[12px] font-semibold text-white/90">
                  <MapPin size={12} className="inline -mt-0.5" /> {raid.location} · {timeStr}
                </p>
              </div>
            </div>
          </motion.div>
        </section>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="grid grid-cols-3 gap-2.5 px-4 py-4"
        >
          <div className="rounded-[24px] border border-white/45 bg-white/62 py-4 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <p className="text-[20px] font-extrabold text-emerald-600">{raid.participantCount}</p>
            <p className="mt-1 text-[10px] font-bold text-slate-400">참여자</p>
          </div>
          <div className="rounded-[24px] border border-white/45 bg-white/62 py-4 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <p className="text-[20px] font-extrabold text-slate-900">{raid.targetCount}</p>
            <p className="mt-1 text-[10px] font-bold text-slate-400">목표 인원</p>
          </div>
          <div className="rounded-[24px] border border-white/45 bg-white/62 py-4 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <p className={`text-[20px] font-extrabold ${isActive ? 'text-amber-500' : 'text-slate-900'}`}>{remainingLabel}</p>
            <p className="mt-1 text-[10px] font-bold text-slate-400">{isActive ? '남은 시간' : '시작까지'}</p>
          </div>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={2}
          className="mx-4 mb-3 rounded-[28px] border border-white/45 bg-white/58 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <h3 className="mb-3 text-[15px] font-extrabold text-slate-900">클린업 소개</h3>
          {raid.raidType === 'CITIZEN' && raid.hostNickname && (
            <div className="mb-2 flex items-center gap-1.5">
              <span className="rounded-full bg-sky-50 px-2 py-0.5 text-[11px] font-bold text-sky-700">
                주최 · {raid.hostNickname}
              </span>
            </div>
          )}
          <p className="rounded-[20px] bg-white/65 p-4 text-[13px] font-semibold leading-[1.8] text-slate-600">
            {raid.description || `${raid.location} 일대에서 진행되는 환경 정화 클린업이에요.\n\n현장에서 QR을 스캔하면 참여 인증과 함께 120점이 적립돼요.`}
          </p>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="mx-4 mb-3 rounded-[28px] border border-white/45 bg-white/58 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <h3 className="mb-3 text-[15px] font-extrabold text-slate-900">참여 현황</h3>
          <div className="rounded-[20px] bg-white/65 p-4">
            <div className="mb-2 flex justify-between text-[12px] font-bold text-slate-500">
              <span>참여자 {raid.participantCount}명</span>
              <span>목표 {raid.targetCount}명</span>
            </div>
            <div className="h-2 overflow-hidden rounded-full bg-slate-200/70">
              <motion.div
                className="h-full rounded-full bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500"
                initial={{ width: 0 }}
                animate={{ width: `${progress}%` }}
                transition={{ duration: 1, ease: 'easeOut', delay: 0.3 }}
              />
            </div>
            <p className="mt-1.5 text-right text-[11px] font-semibold text-emerald-600">{Math.round(progress)}% 달성</p>
          </div>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={4}
          className="flex gap-3 px-4"
        >
          {isActive ? (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={handleQR}
                className="flex-[2] rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]"
              >
                QR로 참여 인증하기
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
            </>
          ) : isScheduled ? (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={handleApply}
                disabled={applyDone || applyMutation.isPending}
                className={`flex-[2] rounded-[22px] py-3.5 text-[14px] font-bold transition-colors ${
                  applyDone
                    ? 'bg-slate-100 text-slate-400'
                    : 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
                }`}
              >
                {applyDone ? (
                  <span className="flex items-center justify-center gap-1.5">
                    <Check size={16} /> 신청 완료
                  </span>
                ) : applyMutation.isPending ? (
                  '신청 중...'
                ) : (
                  '참여 신청하기'
                )}
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
            </>
          ) : null}
        </motion.div>
      </div>

      <AnimatePresence>
        {showHostError && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 z-50 bg-black/40"
              onClick={() => setShowHostError(false)}
            />
            <div className="fixed inset-0 z-50 flex items-center justify-center px-5">
              <motion.div
                initial={{ opacity: 0, scale: 0.9, y: 20 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                exit={{ opacity: 0, scale: 0.9, y: 20 }}
                className="w-full max-w-[320px] rounded-2xl bg-white p-6 text-center shadow-float"
              >
                <div className="text-4xl mb-3">🐢</div>
                <h3 className="text-[17px] font-extrabold text-gray-900 mb-2">참여 신청 불가</h3>
                <p className="text-[13px] font-medium text-gray-400 mb-5 leading-relaxed">
                  본인이 만든 클린업은<br />참여 신청할 수 없습니다
                </p>
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => setShowHostError(false)}
                  className="w-full py-3.5 rounded-xl bg-primary-500 text-white text-[14px] font-bold"
                >
                  확인
                </motion.button>
              </motion.div>
            </div>
          </>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {applyDone && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-24 left-0 right-0 z-40 mx-auto flex w-fit items-center gap-2 rounded-full bg-gray-800 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Check size={16} className="text-primary-400" />
            참여 신청이 완료됐어요!
          </motion.div>
        )}
      </AnimatePresence>

      <QrScannerSheet
        open={showScanner}
        raidId={id!}
        onClose={() => setShowScanner(false)}
        onSuccess={handleVerifySuccess}
      />

      <QrCertModal
        open={!!verifyResult}
        result={verifyResult}
        isLoggedIn={isLoggedIn}
        onClose={() => setVerifyResult(null)}
      />

      <ChatSheet open={showChat} raid={raid} onClose={() => setShowChat(false)} />
    </div>
  )
}
