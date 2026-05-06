import { useState, useEffect } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, MapPin, Check, Play, Square, QrCode } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { useRaidParticipation } from '@/hooks/useRaidParticipation'
import { useMyParticipation } from '@/hooks/useMyParticipation'
import { useLiveNow } from '@/hooks/useLiveNow'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import ChatSheet from '@/components/modals/ChatSheet'
import HostQrModal from '@/components/modals/HostQrModal'
import type { HostQrSession, Raid, VerifyResponse } from '@/types'
import { isTodayDate } from '@/utils/format'
import { canCancelBeforeStart, canHostStartRaid, getStartCountdownLabel, isRaidDelayed, isRaidExpired } from '@/utils/raidTiming'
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

function formatDayTime(d: string) {
  return `${isTodayDate(d) ? '오늘' : formatDate(d)} ${formatTime(d)}`
}

function formatTimeRange(startAt: string, endAt?: string | null) {
  if (!endAt) return `${formatDayTime(startAt)} ~ 종료 시간 미설정`
  const sameDay = new Date(startAt).toDateString() === new Date(endAt).toDateString()
  return sameDay
    ? `${formatDayTime(startAt)} ~ ${formatTime(endAt)}`
    : `${formatDayTime(startAt)} ~ ${formatDayTime(endAt)}`
}

export default function RaidDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const currentUserId = useAuthStore((s) => s.user?.userId)

  const [showScanner, setShowScanner] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [showHostQr, setShowHostQr] = useState(false)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [applyDone, setApplyDone] = useState(false)
  const now = useLiveNow(30_000)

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
    refetchInterval: showChat ? 5000 : false,
  })

  const isHost = !!raid?.hostUserId && !!currentUserId && raid.hostUserId === currentUserId

  const { data: myParticipation } = useMyParticipation(id ?? '')
  const participation = useRaidParticipation(id ?? '')
  const applyMutation = participation.apply

  const hostQrQuery = useQuery<HostQrSession | null>({
    queryKey: ['raid', id, 'host-qr'],
    queryFn: async () => {
      try {
        const response = await raidApi.getHostQrSession(id!)
        return response.data
      } catch (error) {
        const status = (error as { response?: { status?: number } }).response?.status
        if (status === 422) {
          return null
        }
        throw error
      }
    },
    enabled: false,
    retry: false,
  })

  const activateMutation = useMutation({
    mutationFn: () => raidApi.activateRaid(id!).then((r) => r.data),
    onSuccess: (session) => {
      queryClient.setQueryData(['raid', id, 'host-qr'], session)
      queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['raid', id] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      setShowHostQr(true)
    },
  })

  const reissueMutation = useMutation({
    mutationFn: () => raidApi.reissueHostQr(id!).then((r) => r.data),
    onSuccess: (session) => {
      queryClient.setQueryData(['raid', id, 'host-qr'], session)
      setShowHostQr(true)
    },
  })

  const completeMutation = useMutation({
    mutationFn: () => raidApi.completeRaid(id!),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['raid', id, 'host-qr'] })
      queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['raid', id] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      setShowHostQr(false)
    },
  })

  const cancelRaidMutation = useMutation({
    mutationFn: () => raidApi.cancelRaid(id!),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      navigate(ROUTES.RAID)
    },
  })

  const isExpired = raid ? isRaidExpired(raid, now) : false

  useEffect(() => {
    if (isExpired) navigate(ROUTES.RAID, { replace: true })
  }, [isExpired, navigate])

  if (!raid || isExpired) {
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

  if (raid.status === 'COMPLETED') {
    return (
      <Navigate
        to={raid.raidType === 'OFFICIAL' ? buildRoute.recordDetail(raid.raidId) : buildRoute.userRecord(raid.raidId)}
        replace
      />
    )
  }

  const isActive = raid.status === 'ACTIVE'
  const isScheduled = raid.status === 'SCHEDULED'
  const isDelayed = isRaidDelayed(raid, now)
  const canHostStart = canHostStartRaid(raid, now)
  const canCancelScheduled = canCancelBeforeStart(raid, now)
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0
  const hostSession = hostQrQuery.data ?? null
  const hasApplied = !!myParticipation && myParticipation.status !== 'CANCELLED'
  const isAlreadyVerified = myParticipation?.status === 'VERIFIED' || myParticipation?.status === 'COMPLETED'
  const canScanParticipation = hasApplied && !isAlreadyVerified

  let remainingLabel = ''
  let remainingCaption = isActive ? '남은 시간' : '시작까지'
  if (isActive && raid.endsAt) {
    const diff = new Date(raid.endsAt).getTime() - now
    if (diff > 0) {
      const h = Math.floor(diff / 3600000)
      const m = Math.floor((diff % 3600000) / 60000)
      remainingLabel = h > 0 ? `${h}h ${m}m` : `${m}m`
    } else {
      remainingLabel = '곧 종료'
    }
  } else if (isActive) {
    remainingLabel = '미설정'
    remainingCaption = '종료 시간'
  } else if (isScheduled) {
    remainingLabel = getStartCountdownLabel(raid.scheduledAt, now)
    remainingCaption = isDelayed ? '지연됨' : '시작까지'
  }

  const timeStr =
    isActive && raid.startedAt
      ? formatTimeRange(raid.startedAt, raid.endsAt)
      : formatTimeRange(raid.scheduledAt, raid.endsAt)

  function handleApply() {
    if (!isLoggedIn) {
      navigate(ROUTES.LOGIN)
      return
    }

    applyMutation.mutate(undefined, {
      onSuccess: () => {
        setApplyDone(true)
        queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
        queryClient.invalidateQueries({ queryKey: ['raid', id] })
        queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
        queryClient.invalidateQueries({ queryKey: ['participation', String(id)] })
        if (isActive) {
          setShowScanner(true)
        }
      },
    })
  }

  function handleParticipationCancel() {
    participation.cancel.mutate(undefined, {
      onSuccess: () => {
        queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
        queryClient.invalidateQueries({ queryKey: ['raid', id] })
        queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
        queryClient.invalidateQueries({ queryKey: ['participation', String(id)] })
      },
    })
  }

  function handleVerifySuccess(result: VerifyResponse) {
    setShowScanner(false)
    setVerifyResult(result)
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
    queryClient.invalidateQueries({ queryKey: ['participation', String(id)] })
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
          {isActive ? '진행 중' : isScheduled ? (isDelayed ? '지연됨' : '예정') : '종료'}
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
                    {isActive ? `남은 시간 ${remainingLabel}` : `${remainingCaption} ${remainingLabel}`}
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
                  <MapPin size={12} className="inline -mt-0.5" /> {raid.location}
                </p>
                <p className="mt-1 text-[12px] font-semibold text-white/90">
                  일정 · {timeStr}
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
            <p className="mt-1 text-[10px] font-bold text-slate-400">{remainingCaption}</p>
          </div>
        </motion.div>

        {isHost && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="mx-4 mb-3 rounded-[28px] border border-emerald-100 bg-white/72 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-[15px] font-extrabold text-slate-900">호스트 관리</p>
                <p className="mt-1 text-[12px] font-medium leading-[1.7] text-slate-500">
                  시작 시 참여 인증용 QR이 생성되고, 종료하면 현재 QR은 자동으로 무효화됩니다.
                </p>
              </div>
              <span className="rounded-full bg-emerald-50 px-3 py-1 text-[11px] font-bold text-emerald-700">
                만든 사람 전용
              </span>
            </div>
            {isActive && hostSession && (
              <div className="mt-4 rounded-[20px] bg-emerald-50/80 px-4 py-3">
                <p className="text-[12px] font-bold text-emerald-800">현재 QR 활성화됨</p>
                <p className="mt-1 text-[11px] font-medium text-emerald-700">
                  최근 발급 {new Date(hostSession.issuedAt).toLocaleString('ko-KR')}
                </p>
              </div>
            )}
          </motion.div>
        )}

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="mx-4 mb-3 rounded-[28px] border border-white/45 bg-white/58 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <h3 className="mb-3 text-[15px] font-extrabold text-slate-900">클린업 소개</h3>
          {raid.hostNickname && (
            <div className="mb-2 flex items-center gap-1.5">
              <span className="rounded-full bg-sky-50 px-2 py-0.5 text-[11px] font-bold text-sky-700">
                주최 · {raid.hostNickname}
              </span>
            </div>
          )}
          <p className="rounded-[20px] bg-white/65 p-4 text-[13px] font-semibold leading-[1.8] text-slate-600">
            {raid.description || `${raid.location} 일대에서 진행되는 환경 정화 클린업이에요.\n\n현장에서 QR을 스캔하면 참여 인증과 함께 포인트가 적립돼요.`}
          </p>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={4}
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
          custom={5}
          className="flex gap-3 px-4"
        >
          {isHost && isScheduled && canHostStart && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => activateMutation.mutate()}
                disabled={activateMutation.isPending}
                className="flex-[2] rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] disabled:opacity-60"
              >
                <span className="flex items-center justify-center gap-2">
                  <Play size={16} />
                  {activateMutation.isPending ? '클린업 시작 중...' : '클린업 시작하기'}
                </span>
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
              {isHost && (
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => navigate(buildRoute.raidEdit(raid.raidId))}
                  className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
                >
                  수정하기
                </motion.button>
              )}
            </>
          )}

          {isHost && isScheduled && !canHostStart && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                disabled
                className="flex-[2] rounded-[22px] bg-slate-100 py-3.5 text-[14px] font-bold text-slate-400"
              >
                시작 30분 전부터 가능
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={canCancelScheduled ? () => cancelRaidMutation.mutate() : undefined}
                disabled={!canCancelScheduled || cancelRaidMutation.isPending}
                className={`flex-1 rounded-[22px] py-3.5 text-[13px] font-bold ${
                  canCancelScheduled ? 'bg-red-500 text-white' : 'bg-slate-100 text-slate-400'
                }`}
              >
                {canCancelScheduled
                  ? cancelRaidMutation.isPending ? '취소 중...' : '클린업 취소'
                  : '취소 마감'}
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
            </>
          )}

          {isHost && isScheduled && !canHostStart && (
            <motion.button
              whileTap={{ scale: 0.97 }}
              onClick={() => navigate(buildRoute.raidEdit(raid.raidId))}
              className="rounded-[22px] border border-white/45 bg-white/62 px-5 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
            >
              수정하기
            </motion.button>
          )}

          {isHost && isActive && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => {
                  if (hostSession?.qrToken) {
                    setShowHostQr(true)
                    return
                  }
                  reissueMutation.mutate()
                }}
                disabled={reissueMutation.isPending}
                className="flex-[2] rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] disabled:opacity-60"
              >
                <span className="flex items-center justify-center gap-2">
                  <QrCode size={16} />
                  {hostSession?.qrToken
                    ? '현재 QR 보기'
                    : reissueMutation.isPending
                      ? 'QR 발급 중...'
                      : hostSession
                        ? 'QR 코드 재발급'
                        : 'QR 코드 발급'}
                </span>
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => completeMutation.mutate()}
                disabled={completeMutation.isPending}
                className="flex-1 rounded-[22px] bg-slate-900 py-3.5 text-[13px] font-bold text-white disabled:opacity-60"
              >
                <span className="flex items-center justify-center gap-2">
                  <Square size={15} />
                  {completeMutation.isPending ? '종료 중...' : '종료하기'}
                </span>
              </motion.button>
            </>
          )}

          {!isHost && isActive && !hasApplied && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={handleApply}
                disabled={applyMutation.isPending}
                className="flex-[2] rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] disabled:opacity-60"
              >
                {applyMutation.isPending ? '참여 신청 중...' : '참여 신청하고 인증하기'}
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
            </>
          )}

          {!isHost && isActive && canScanParticipation && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowScanner(true)}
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
          )}

          {!isHost && isActive && isAlreadyVerified && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                disabled
                className="flex-[2] rounded-[22px] bg-slate-100 py-3.5 text-[14px] font-bold text-slate-400"
              >
                <span className="flex items-center justify-center gap-1.5">
                  <Check size={16} /> 참여 인증 완료
                </span>
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 rounded-[22px] border border-white/45 bg-white/62 py-3.5 text-[13px] font-bold text-slate-600 backdrop-blur-lg"
              >
                채팅
              </motion.button>
            </>
          )}

          {!isHost && isScheduled && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={hasApplied && canCancelScheduled ? handleParticipationCancel : handleApply}
                disabled={(hasApplied && !canCancelScheduled) || applyMutation.isPending || participation.cancel.isPending}
                className={`flex-[2] rounded-[22px] py-3.5 text-[14px] font-bold transition-colors ${
                  hasApplied || applyDone
                    ? canCancelScheduled
                      ? 'bg-red-50 text-red-600'
                      : 'bg-slate-100 text-slate-400'
                    : 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
                }`}
              >
                {hasApplied || applyDone ? (
                  canCancelScheduled ? '참여 취소하기' : '취소 마감'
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
          )}
        </motion.div>
      </div>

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

      <HostQrModal
        open={showHostQr}
        session={hostSession}
        onClose={() => setShowHostQr(false)}
        onReissue={() => reissueMutation.mutate()}
        reissuing={reissueMutation.isPending}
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
