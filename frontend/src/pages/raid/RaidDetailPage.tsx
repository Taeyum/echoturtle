import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  Bot,
  CalendarDays,
  Check,
  ChevronLeft,
  Clock3,
  MapPin,
  MessageCircle,
  Pencil,
  Play,
  QrCode,
  Recycle,
  Share2,
  Square,
  Target,
  Trash2,
  UserRound,
  Users,
  XCircle,
} from 'lucide-react'
import { raidApi } from '@/api/raid'
import { userApi } from '@/api/user'
import { useRaidParticipation } from '@/hooks/useRaidParticipation'
import { useMyParticipation } from '@/hooks/useMyParticipation'
import { useLiveNow } from '@/hooks/useLiveNow'
import { useRaidLiveTrashStats } from '@/hooks/useRaidLiveTrashStats'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import ChatSheet from '@/components/modals/ChatSheet'
import HostQrModal from '@/components/modals/HostQrModal'
import type {
  HostQrSession,
  Raid,
  RaidLiveTrashPhotoResponse,
  RaidLiveTrashStats,
  RaidLiveTrashTypeCount,
  UserProfileResponse,
  VerifyResponse,
} from '@/types'
import { isTodayDate } from '@/utils/format'
import {
  canCancelBeforeStart,
  canHostStartRaid,
  getStartCountdownLabel,
  isRaidDelayed,
  isRaidExpired,
} from '@/utils/raidTiming'
import { isKakaoKeySet, loadKakaoBasicMap } from '@/utils/kakaoMap'
import { createRaidInstagramShareImage } from '@/utils/instagramShareImage'
import backgroundPng from '@/assets/background.png'

const fadeUp = {
  hidden: { opacity: 0, y: 18 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.06, duration: 0.45 },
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
  if (!endAt) return `${formatDayTime(startAt)} ~ 종료 시간 미정`
  const sameDay = new Date(startAt).toDateString() === new Date(endAt).toDateString()
  return sameDay
    ? `${formatDayTime(startAt)} ~ ${formatTime(endAt)}`
    : `${formatDayTime(startAt)} ~ ${formatDayTime(endAt)}`
}

export default function RaidDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const currentUserId = useAuthStore((s) => s.user?.id ?? s.user?.userId ?? null)
  const storedUserRole = useAuthStore((s) => s.user?.role ?? null)

  const [showScanner, setShowScanner] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [showHostQr, setShowHostQr] = useState(false)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [qrCertShareOnly, setQrCertShareOnly] = useState(false)
  const [lastVerifyResult, setLastVerifyResult] = useState<VerifyResponse | null>(null)
  const [applyDone, setApplyDone] = useState(false)
  const [shareCopied, setShareCopied] = useState(false)
  const [showShareSheet, setShowShareSheet] = useState(false)
  const [instagramSharing, setInstagramSharing] = useState(false)
  const [selectedTrashType, setSelectedTrashType] = useState<RaidLiveTrashTypeCount | null>(null)
  const now = useLiveNow(30_000)
  const backTo = (location.state as { from?: string } | null)?.from ?? ROUTES.RAID

  useEffect(() => {
    setLastVerifyResult(null)
  }, [id])

  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'auto' })
    document.querySelector('main')?.scrollTo({ top: 0, behavior: 'auto' })
    scrollRef.current?.scrollTo({ top: 0, behavior: 'auto' })
  }, [id])

  useEffect(() => {
    setLastVerifyResult(null)
  }, [id])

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

  const { data: currentUserProfile } = useQuery<UserProfileResponse>({
    queryKey: ['user', 'me'],
    queryFn: () => userApi.getMe().then((r) => r.data),
    enabled: isLoggedIn,
    staleTime: 30_000,
  })

  const isHost = !!raid?.hostUserId && !!currentUserId && raid.hostUserId === currentUserId
  const effectiveUserRole = currentUserProfile?.role ?? storedUserRole
  const canControlRobot = effectiveUserRole === 'ADMIN' || effectiveUserRole === 'SUPER_ADMIN'

  const { data: myParticipation } = useMyParticipation(id ?? '', isLoggedIn)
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
        if (status === 422) return null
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
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'created-raids'] })
      queryClient.invalidateQueries({ queryKey: ['official-records'] })
      queryClient.invalidateQueries({ queryKey: ['citizen-records'] })
      queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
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

  const liveTrashEnabled = !!raid && raid.raidType === 'OFFICIAL' && raid.status === 'ACTIVE'
  const liveTrashStats = useRaidLiveTrashStats(id ?? '', liveTrashEnabled)
  const liveTrashPhotosQuery = useQuery<RaidLiveTrashPhotoResponse>({
    queryKey: ['raid', id, 'live-trash-photos', selectedTrashType?.classId],
    queryFn: () =>
      raidApi
        .getLiveTrashPhotos(id!, { classId: selectedTrashType!.classId, size: 20 })
        .then((response) => response.data),
    enabled: !!id && liveTrashEnabled && !!selectedTrashType,
    retry: 1,
  })
  const isExpired = raid ? isRaidExpired(raid) : false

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
        <div className="h-16 border-b border-white/35 bg-white/70" />
        <div className="px-4 pt-5">
          <div className="h-[230px] rounded-[34px] bg-white/55" />
        </div>
        <div className="space-y-3 px-4 py-4">
          <div className="h-24 rounded-[26px] bg-white/55" />
          <div className="h-32 rounded-[26px] bg-white/55" />
        </div>
      </div>
    )
  }

  const isActive = raid.status === 'ACTIVE'
  const isScheduled = raid.status === 'SCHEDULED'
  const isDelayed = isRaidDelayed(raid, now)
  const canHostStart = canHostStartRaid(raid, now)
  const canCancelScheduled = canCancelBeforeStart(raid, now)
  const canHostCancelScheduled = canCancelScheduled || (isHost && isScheduled && isDelayed)
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0
  const hostSession: any = hostQrQuery.data ?? null
  const verifiedParticipationResult: VerifyResponse | null =
    myParticipation && (myParticipation.status === 'VERIFIED' || myParticipation.status === 'COMPLETED')
      ? {
          id: myParticipation.id,
          participationId: myParticipation.id,
          raidId: myParticipation.raidId,
          userId: myParticipation.userId,
          actorStateAtCreation: myParticipation.actorStateAtCreation,
          status: 'VERIFIED',
          verifiedAt: myParticipation.verifiedAt ?? myParticipation.completedAt ?? new Date().toISOString(),
        }
      : null
  const verifyShareResult = lastVerifyResult ?? verifiedParticipationResult
  const hasApplied = !!myParticipation && myParticipation.status !== 'CANCELLED'
  const isAlreadyVerified = !!verifyShareResult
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
      remainingLabel = '종료 대기'
    }
  } else if (isActive) {
    remainingLabel = '미정'
    remainingCaption = '종료 시간'
  } else if (isScheduled) {
    remainingLabel = getStartCountdownLabel(raid.scheduledAt, now)
    remainingCaption = isDelayed ? '시작 지연' : '시작까지'
  }

  if (raid.status === 'COMPLETED') {
    return (
      <Navigate
        to={raid.raidType === 'OFFICIAL' ? buildRoute.recordDetail(raid.raidId) : buildRoute.userRecord(raid.raidId)}
        replace
      />
    )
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
        if (isActive) setShowScanner(true)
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
    setQrCertShareOnly(false)
    setVerifyResult(result)
    setLastVerifyResult(result)
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'badges'] })
    queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
    queryClient.invalidateQueries({ queryKey: ['raid', id] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
    queryClient.invalidateQueries({ queryKey: ['participation', String(id)] })
    queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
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

  async function handleRaidShare() {
    if (!raid) return
    const targetRaid = raid
    const url = `${window.location.origin}${buildRoute.raidDetail(targetRaid.raidId)}`
    const shareText = `${formatTimeRange(targetRaid.scheduledAt, targetRaid.endsAt)} · ${targetRaid.location}에서 함께 플로깅해요.`
    try {
      const kakao = await loadKakaoSdk()
      if (!kakao) {
        await navigator.clipboard.writeText(`${targetRaid.title} ${url}`)
        setShareCopied(true)
        setTimeout(() => setShareCopied(false), 2000)
        return
      }

      kakao.Share.sendDefault({
        objectType: 'feed',
        content: {
          title: targetRaid.title,
          description: shareText,
          imageUrl: `${window.location.origin}/favicon.png`,
          link: {
            mobileWebUrl: url,
            webUrl: url,
          },
        },
        itemContent: {
          profileText: 'EchoTurtle',
          titleImageText: '플로깅에 초대합니다!',
          items: [
            { item: '일시', itemOp: formatTimeRange(targetRaid.scheduledAt, targetRaid.endsAt) },
            { item: '장소', itemOp: targetRaid.location },
            { item: '인원', itemOp: `${targetRaid.participantCount}/${targetRaid.targetCount}명` },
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
      await navigator.clipboard.writeText(`${targetRaid.title} ${url}`)
      setShareCopied(true)
      setTimeout(() => setShareCopied(false), 2000)
    }
  }

  async function handleInstagramShare() {
    if (!raid) return
    setInstagramSharing(true)
    const url = `${window.location.origin}${buildRoute.raidDetail(raid.raidId)}`
    const instagramText = `${raid.title}\n${raid.location}에서 함께 에코 플로깅해요.\n${url}`
    try {
      await navigator.clipboard.writeText(instagramText)
      setShareCopied(true)
      setTimeout(() => setShareCopied(false), 2500)
    } catch {
      // Some browsers block clipboard writes during file sharing. Sharing still continues.
    }
    try {
      const imageFile = await createRaidInstagramShareImage(raid, timeStr, remainingLabel)
      if (navigator.canShare?.({ files: [imageFile] })) {
        await navigator.share({
          title: raid.title,
          url,
          text: instagramText,
          files: [imageFile],
        })
        return
      }

      const imageUrl = URL.createObjectURL(imageFile)
      const link = document.createElement('a')
      link.href = imageUrl
      link.download = imageFile.name
      document.body.appendChild(link)
      link.click()
      link.remove()
      URL.revokeObjectURL(imageUrl)
      setShareCopied(true)
      setTimeout(() => setShareCopied(false), 2500)
    } catch {
      await navigator.clipboard.writeText(instagramText)
      setShareCopied(true)
      setTimeout(() => setShareCopied(false), 2500)
    } finally {
      setInstagramSharing(false)
      setShowShareSheet(false)
    }
  }

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(247,255,252,0.97) 0%, rgba(236,250,255,0.95) 34%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-28 left-1/2 h-72 w-72 -translate-x-1/2 rounded-full bg-white/55 blur-3xl" />
        <div className="absolute left-[-60px] top-28 h-44 w-44 rounded-full bg-emerald-200/38 blur-3xl" />
        <div className="absolute right-[-64px] top-52 h-48 w-48 rounded-full bg-sky-200/36 blur-3xl" />
      </div>

      <header className="hidden">
        <button
          onClick={() => navigate(backTo)}
          className="mr-3 flex h-10 w-10 items-center justify-center rounded-full bg-white/72 text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)]"
        >
          <ChevronLeft size={22} />
        </button>
        <div className="min-w-0 flex-1">
          <p className="truncate text-[16px] font-black tracking-[-0.03em] text-slate-900">{raid.title}</p>
        </div>
        <span
          className={`rounded-full px-3 py-1.5 text-[11px] font-extrabold ${
            isActive ? 'bg-emerald-100 text-emerald-700' : isScheduled ? 'bg-sky-100 text-sky-700' : 'bg-slate-100 text-slate-500'
          }`}
        >
          {isActive ? '진행 중' : isScheduled ? (isDelayed ? '지연됨' : '예정') : '종료'}
        </span>
      </header>

      <div ref={scrollRef} className="relative z-10 flex-1 overflow-y-auto pb-28">
        <section className="px-4 pt-5">
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={0}
            className="relative overflow-hidden rounded-[34px] border border-white/60 bg-white/56 p-4 shadow-[0_26px_70px_rgba(15,23,42,0.09)] backdrop-blur-2xl sm:p-5"
          >
            <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_20%_0%,rgba(16,185,129,0.18),transparent_34%),radial-gradient(circle_at_100%_22%,rgba(56,189,248,0.2),transparent_34%)]" />
            <div className="relative">
              <div className="mb-3 flex items-center justify-between gap-2.5 sm:mb-5 sm:gap-3">
                <button
                  onClick={() => navigate(backTo)}
                  className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-white/70 text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)] backdrop-blur-xl"
                >
                  <ChevronLeft size={22} />
                </button>
                <p className="min-w-0 flex-1 truncate text-[16px] font-black tracking-[-0.035em] text-slate-950 sm:text-[17px]">
                  {raid.title}
                </p>
                {false && remainingLabel && (
                  <span className="flex items-center gap-1.5 rounded-full bg-white/80 px-3 py-1.5 text-[11px] font-extrabold text-slate-700 shadow-[0_8px_22px_rgba(15,23,42,0.06)]">
                    <span className="text-emerald-700">{isActive ? '진행 중' : isScheduled ? (isDelayed ? '지연됨' : '예정') : '종료'}</span>
                    <span className="h-1 w-1 rounded-full bg-slate-300" />
                    <span>{remainingCaption} {remainingLabel}</span>
                  </span>
                )}
                  <button
                    type="button"
                    onClick={() => setShowShareSheet(true)}
                    aria-label="플로깅 공유하기"
                  className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-white/80 text-slate-600 shadow-[0_8px_22px_rgba(15,23,42,0.06)] backdrop-blur-xl active:scale-95"
                >
                  <Share2 size={15} />
                </button>
                <span className="rounded-full bg-white/80 px-3 py-1.5 text-[11px] font-extrabold text-emerald-700 shadow-[0_8px_22px_rgba(15,23,42,0.06)]">
                  {isActive ? '진행 중' : isScheduled ? (isDelayed ? '지연됨' : '예정') : '종료'}
                </span>
              </div>

              <div className="flex items-end justify-between gap-3 sm:gap-5">
                <div className="min-w-0 flex-1">
                  <div className="space-y-0.5">
                    <RaidLocationMap raid={raid} compact />
                    <div className="flex min-w-0 items-center gap-2 rounded-[16px] bg-white/72 px-3.5 py-2 text-[13px] font-bold text-slate-700">
                      <MapPin size={16} className="translate-y-[15px] shrink-0 text-emerald-600" />
                      <span className="translate-y-[15px] truncate">{raid.location}</span>
                    </div>
                    <div className="flex min-w-0 items-center gap-2 rounded-[16px] bg-white/72 px-3.5 py-2 text-[13px] font-bold text-slate-700">
                      <CalendarDays size={16} className="shrink-0 text-sky-600" />
                      <span className="truncate">{timeStr}</span>
                    </div>
                  </div>
                </div>

                <div className="hidden h-28 w-24 shrink-0 rounded-[28px] bg-gradient-to-br from-emerald-400/25 via-teal-300/25 to-sky-300/30 p-3 sm:block">
                  <div className="flex h-full w-full items-center justify-center rounded-[22px] border border-white/55 bg-white/62">
                    <MapPin size={32} className="text-emerald-600" />
                  </div>
                </div>
              </div>

              <div className="mt-2.5 grid grid-cols-3 gap-1.5 sm:mt-3">
                <div className="flex min-h-[68px] flex-col items-center justify-start rounded-[18px] border border-white/35 bg-white/34 px-2 py-2 text-center shadow-[0_10px_24px_rgba(15,23,42,0.035)] backdrop-blur-md sm:min-h-[82px] sm:py-2.5">
                  <Users size={17} className="mb-1 text-emerald-600" />
                  <p className="h-6 text-[20px] font-black leading-6 text-emerald-600">{raid.participantCount}</p>
                  <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">참여자</p>
                </div>
                <div className="flex min-h-[68px] flex-col items-center justify-start rounded-[18px] border border-white/35 bg-white/34 px-2 py-2 text-center shadow-[0_10px_24px_rgba(15,23,42,0.035)] backdrop-blur-md sm:min-h-[82px] sm:py-2.5">
                  <Target size={17} className="mb-1 text-sky-600" />
                  <p className="h-6 text-[20px] font-black leading-6 text-slate-900">{raid.targetCount}</p>
                  <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">목표 인원</p>
                </div>
                <div className="flex min-h-[68px] flex-col items-center justify-start rounded-[18px] border border-white/35 bg-white/34 px-2 py-2 text-center shadow-[0_10px_24px_rgba(15,23,42,0.035)] backdrop-blur-md sm:min-h-[82px] sm:py-2.5">
                  <Clock3 size={17} className={`mb-1 ${isActive ? 'text-amber-500' : 'text-emerald-600'}`} />
                  <p className={`h-6 max-w-full truncate text-[16px] font-black leading-6 ${isActive ? 'text-amber-500' : 'text-slate-900'}`}>{remainingLabel}</p>
                  <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">{remainingCaption}</p>
                </div>
              </div>
            </div>
          </motion.div>
        </section>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="hidden"
        >
          <div className="rounded-[24px] border border-white/55 bg-white/66 px-2 py-4 text-center shadow-[0_18px_42px_rgba(15,23,42,0.06)] backdrop-blur-xl">
            <Users size={18} className="mx-auto mb-1.5 text-emerald-600" />
            <p className="text-[21px] font-black text-emerald-600">{raid.participantCount}</p>
            <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">참여자</p>
          </div>
          <div className="rounded-[24px] border border-white/55 bg-white/66 px-2 py-4 text-center shadow-[0_18px_42px_rgba(15,23,42,0.06)] backdrop-blur-xl">
            <Target size={18} className="mx-auto mb-1.5 text-sky-600" />
            <p className="text-[21px] font-black text-slate-900">{raid.targetCount}</p>
            <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">목표 인원</p>
          </div>
          <div className="rounded-[24px] border border-white/55 bg-white/66 px-2 py-4 text-center shadow-[0_18px_42px_rgba(15,23,42,0.06)] backdrop-blur-xl">
            <Clock3 size={18} className={`mx-auto mb-1.5 ${isActive ? 'text-amber-500' : 'text-emerald-600'}`} />
            <p className={`truncate text-[18px] font-black ${isActive ? 'text-amber-500' : 'text-slate-900'}`}>{remainingLabel}</p>
            <p className="mt-0.5 text-[10px] font-extrabold text-slate-400">{remainingCaption}</p>
          </div>
        </motion.div>

        {liveTrashEnabled && (
          <LiveTrashStatsCard
            stats={liveTrashStats.stats}
            lastDetectedClassId={liveTrashStats.lastDetected?.classId ?? null}
            isRealtime={liveTrashStats.isRealtime}
            onSelectType={setSelectedTrashType}
          />
        )}

        {false && isHost && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="mx-4 mb-3 mt-3 rounded-[28px] border border-emerald-100/80 bg-white/72 p-5 shadow-[0_18px_44px_rgba(15,23,42,0.06)] backdrop-blur-xl"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-[15px] font-black tracking-[-0.03em] text-slate-900">주최자 관리</p>
                <p className="mt-1 text-[12px] font-semibold leading-[1.7] text-slate-500">
                  시작하면 참여 인증용 QR이 열리고, 종료하면 현재 QR은 자동으로 비활성화됩니다.
                </p>
              </div>
              <span className="shrink-0 rounded-full bg-emerald-50 px-3 py-1 text-[11px] font-extrabold text-emerald-700">
                주최자 전용
              </span>
            </div>
            {isActive && hostSession && (
              <div className="mt-4 rounded-[20px] bg-emerald-50/80 px-4 py-3">
                <p className="text-[12px] font-extrabold text-emerald-800">현재 QR 활성화됨</p>
                <p className="mt-1 text-[11px] font-semibold text-emerald-700">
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
          className="mx-4 mb-3 mt-4 rounded-[28px] border border-white/35 bg-white/38 p-5 shadow-[0_14px_34px_rgba(15,118,110,0.045)] backdrop-blur-xl"
        >
          <div className="mb-3 flex items-center justify-between gap-3">
            <h3 className="text-[15px] font-black tracking-[-0.03em] text-slate-900">플로깅 소개</h3>
            {raid.hostNickname && (
              <span className="flex max-w-[50%] items-center gap-1.5 truncate rounded-full bg-sky-50 px-2.5 py-1 text-[11px] font-extrabold text-sky-700">
                <UserRound size={12} />
                <span className="truncate">{raid.hostNickname}</span>
              </span>
            )}
          </div>
          <p className="rounded-[22px] bg-white/42 p-4 text-[13px] font-semibold leading-[1.8] text-slate-600">
            {raid.description ||
              `${raid.location} 일대에서 진행되는 환경 정화 플로깅입니다.\n\n현장에서 QR을 스캔하면 참여 인증과 함께 포인트가 적립됩니다.`}
          </p>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={4}
          className="mx-4 mb-4 rounded-[28px] border border-white/35 bg-white/38 p-5 shadow-[0_14px_34px_rgba(15,118,110,0.045)] backdrop-blur-xl"
        >
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-[15px] font-black tracking-[-0.03em] text-slate-900">참여 현황</h3>
            <span className="text-[12px] font-extrabold text-emerald-600">{Math.round(progress)}% 달성</span>
          </div>
          <div className="rounded-[22px] bg-white/42 p-4">
            <div className="mb-2 flex justify-between text-[12px] font-extrabold text-slate-500">
              <span>참여자 {raid.participantCount}명</span>
              <span>목표 {raid.targetCount}명</span>
            </div>
            <div className="h-2.5 overflow-hidden rounded-full bg-slate-200/70">
              <motion.div
                className="h-full rounded-full bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500"
                initial={{ width: 0 }}
                animate={{ width: `${progress}%` }}
                transition={{ duration: 1, ease: 'easeOut', delay: 0.3 }}
              />
            </div>
          </div>
        </motion.div>

        {isHost && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={5}
            className="mx-4 mb-4 rounded-[28px] border border-emerald-100/70 bg-white/42 p-5 shadow-[0_14px_34px_rgba(15,118,110,0.045)] backdrop-blur-xl"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-[15px] font-black tracking-[-0.03em] text-slate-900">주최자 관리</p>
                <p className="mt-1 text-[12px] font-semibold leading-[1.7] text-slate-500">
                  시작하면 참여 인증용 QR이 열리고, 종료하면 현재 QR은 자동으로 비활성화됩니다.
                </p>
              </div>
              <span className="shrink-0 rounded-full bg-emerald-50/80 px-3 py-1 text-[11px] font-extrabold text-emerald-700">
                주최자 전용
              </span>
            </div>
            {isActive && hostSession && (
              <div className="mt-4 rounded-[20px] bg-emerald-50/70 px-4 py-3">
                <p className="text-[12px] font-extrabold text-emerald-800">현재 QR 활성화됨</p>
                <p className="mt-1 text-[11px] font-semibold text-emerald-700">
                  최근 발급 {new Date(hostSession!.issuedAt).toLocaleString('ko-KR')}
                </p>
              </div>
            )}
          </motion.div>
        )}

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={5}
          className="flex flex-col gap-2.5 px-4"
        >
          {canControlRobot && (
            <motion.button
              whileTap={{ scale: 0.97 }}
              type="button"
              onClick={() => navigate(buildRoute.raidControl(raid.raidId))}
              className="rounded-[22px] bg-slate-900 py-3.5 text-[14px] font-extrabold text-white shadow-[0_14px_32px_rgba(15,23,42,0.18)]"
            >
              <span className="flex items-center justify-center gap-2">
                <Bot size={16} />
                로봇 제어 (관리자 전용)
              </span>
            </motion.button>
          )}

          {isHost && isScheduled && canHostStart && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => activateMutation.mutate()}
                disabled={activateMutation.isPending}
                className="rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-extrabold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] disabled:opacity-60"
              >
                <span className="flex items-center justify-center gap-2">
                  <Play size={16} />
                  {activateMutation.isPending ? '플로깅 시작 중...' : '플로깅 시작하기'}
                </span>
              </motion.button>
              <div className="grid grid-cols-3 gap-2.5">
                <SmallActionButton onClick={() => navigate(buildRoute.raidEdit(raid.raidId))} icon={<Pencil size={15} />} label="수정" />
                <SmallActionButton
                  onClick={canHostCancelScheduled ? () => cancelRaidMutation.mutate() : undefined}
                  disabled={!canHostCancelScheduled || cancelRaidMutation.isPending}
                  icon={<XCircle size={15} />}
                  label={canHostCancelScheduled ? (cancelRaidMutation.isPending ? '취소 중...' : '취소') : '취소 마감'}
                  danger={canHostCancelScheduled}
                />
                <SmallActionButton onClick={() => setShowChat(true)} icon={<MessageCircle size={15} />} label="채팅" />
              </div>
            </>
          )}

          {isHost && isScheduled && !canHostStart && (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                disabled
                className="rounded-[22px] bg-white/72 py-3.5 text-[14px] font-extrabold text-slate-400 shadow-[0_12px_28px_rgba(15,23,42,0.05)]"
              >
                시작 30분 전부터 시작할 수 있어요
              </motion.button>
              <div className="grid grid-cols-3 gap-2.5">
                <SmallActionButton onClick={() => navigate(buildRoute.raidEdit(raid.raidId))} icon={<Pencil size={15} />} label="수정" />
                <SmallActionButton
                  onClick={canHostCancelScheduled ? () => cancelRaidMutation.mutate() : undefined}
                  disabled={!canHostCancelScheduled || cancelRaidMutation.isPending}
                  icon={<XCircle size={15} />}
                  label={canHostCancelScheduled ? (cancelRaidMutation.isPending ? '취소 중...' : '취소') : '취소 마감'}
                  danger={canHostCancelScheduled}
                />
                <SmallActionButton onClick={() => setShowChat(true)} icon={<MessageCircle size={15} />} label="채팅" />
              </div>
            </>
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
                className="rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[14px] font-extrabold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] disabled:opacity-60"
              >
                <span className="flex items-center justify-center gap-2">
                  <QrCode size={16} />
                  {hostSession?.qrToken
                    ? 'QR 보기'
                    : reissueMutation.isPending
                      ? 'QR 발급 중...'
                      : hostSession
                        ? 'QR 다시 발급'
                        : 'QR 발급'}
                </span>
              </motion.button>
              <div className="grid grid-cols-2 gap-2.5">
                <SmallActionButton onClick={() => setShowChat(true)} icon={<MessageCircle size={15} />} label="채팅" />
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => completeMutation.mutate()}
                  disabled={completeMutation.isPending}
                  className="rounded-[20px] bg-slate-800 py-3 text-[13px] font-extrabold text-white disabled:opacity-60"
                >
                  <span className="flex items-center justify-center gap-2">
                    <Square size={15} />
                    {completeMutation.isPending ? '종료 중...' : '종료하기'}
                  </span>
                </motion.button>
              </div>
            </>
          )}

          {!isHost && isActive && !hasApplied && (
            <ParticipantActionButton
              primaryLabel={applyMutation.isPending ? '참여 신청 중...' : '참여 신청하고 인증하기'}
              onPrimaryClick={handleApply}
              primaryDisabled={applyMutation.isPending}
              onChatClick={() => setShowChat(true)}
            />
          )}

          {!isHost && isActive && canScanParticipation && (
            <ParticipantActionButton
              primaryLabel="QR로 참여 인증하기"
              onPrimaryClick={() => setShowScanner(true)}
              onChatClick={() => setShowChat(true)}
            />
          )}

          {!isHost && isActive && isAlreadyVerified && (
            <ParticipantActionButton
              primaryLabel="QR 참여 완료!"
              onPrimaryClick={() => undefined}
              primaryDisabled
              verified
              secondaryLabel="참여 인증 공유하기"
              secondaryIcon={<Share2 size={15} />}
              onSecondaryClick={() => {
                if (verifyShareResult) {
                  setQrCertShareOnly(true)
                  setVerifyResult(verifyShareResult)
                }
              }}
              onChatClick={() => setShowChat(true)}
            />
          )}

          {!isHost && isScheduled && (
            <ParticipantActionButton
              primaryLabel={
                hasApplied || applyDone
                  ? canCancelScheduled
                    ? '참여 취소하기'
                    : '취소 마감'
                  : applyMutation.isPending
                    ? '신청 중...'
                    : '참여 신청하기'
              }
              onPrimaryClick={hasApplied && canCancelScheduled ? handleParticipationCancel : handleApply}
              primaryDisabled={(hasApplied && !canCancelScheduled) || applyMutation.isPending || participation.cancel.isPending}
              danger={hasApplied || applyDone}
              onChatClick={() => setShowChat(true)}
            />
          )}
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={6}
          className="hidden"
        >
          <motion.button
            whileTap={{ scale: 0.97 }}
            type="button"
            onClick={handleRaidShare}
            className="w-full rounded-[20px] border border-yellow-200 bg-[#FEE500] py-3 text-[13px] font-extrabold text-[#3A1D1D] shadow-[0_10px_24px_rgba(15,23,42,0.06)]"
          >
            <span className="flex items-center justify-center gap-2">
              <Share2 size={15} />
              플로깅 공유하기
            </span>
          </motion.button>
          <AnimatePresence>
            {shareCopied && (
              <motion.p
                initial={{ opacity: 0, y: -4 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -4 }}
                className="mt-2 text-center text-[11px] font-bold text-slate-500"
              >
                카카오 공유를 열 수 없어 링크를 복사했어요.
              </motion.p>
            )}
          </AnimatePresence>
        </motion.div>

        {false && isHost && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={6}
            className="mx-4 mb-4 mt-4 rounded-[28px] border border-emerald-100/70 bg-white/42 p-5 shadow-[0_14px_34px_rgba(15,118,110,0.045)] backdrop-blur-xl"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-[15px] font-black tracking-[-0.03em] text-slate-900">주최자 관리</p>
                <p className="mt-1 text-[12px] font-semibold leading-[1.7] text-slate-500">
                  시작하면 참여 인증용 QR이 열리고, 종료하면 현재 QR은 자동으로 비활성화됩니다.
                </p>
              </div>
              <span className="shrink-0 rounded-full bg-emerald-50/80 px-3 py-1 text-[11px] font-extrabold text-emerald-700">
                주최자 전용
              </span>
            </div>
            {isActive && hostSession && (
              <div className="mt-4 rounded-[20px] bg-emerald-50/70 px-4 py-3">
                <p className="text-[12px] font-extrabold text-emerald-800">현재 QR 활성화됨</p>
                <p className="mt-1 text-[11px] font-semibold text-emerald-700">
                  최근 발급 {new Date(hostSession.issuedAt).toLocaleString('ko-KR')}
                </p>
              </div>
            )}
          </motion.div>
        )}
      </div>

      <AnimatePresence>
        {applyDone && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-24 left-0 right-0 z-40 mx-auto flex w-fit items-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Check size={16} className="text-emerald-300" />
            참여 신청이 완료됐어요
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {shareCopied && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-24 left-0 right-0 z-40 mx-auto flex w-fit items-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Share2 size={16} className="text-yellow-300" />
            공유 이미지 저장 또는 링크 복사가 완료됐어요.
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {showShareSheet && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm"
              onClick={() => setShowShareSheet(false)}
            />
            <motion.div
              initial={{ opacity: 0, y: 28 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: 28 }}
              transition={{ type: 'spring', stiffness: 360, damping: 30 }}
              className="fixed inset-x-0 bottom-0 z-50 mx-auto w-full max-w-[430px] rounded-t-[28px] border border-white/70 bg-white p-5 shadow-[0_-18px_52px_rgba(15,23,42,0.18)]"
            >
              <div className="mx-auto mb-4 h-1 w-10 rounded-full bg-slate-200" />
              <div className="mb-4">
                <p className="text-[17px] font-black text-slate-950">플로깅 공유하기</p>
                <p className="mt-1 text-[12px] font-semibold text-slate-400">공유할 플랫폼을 선택해주세요.</p>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={() => {
                    setShowShareSheet(false)
                    void handleRaidShare()
                  }}
                  className="flex flex-col items-center justify-center gap-2 rounded-[20px] border border-[#F0D800] bg-[#FEE500] py-5 text-[#3A1D1D] active:scale-[0.98]"
                >
                  <MessageCircle size={28} />
                  <span className="text-[13px] font-black">카카오톡 공유하기</span>
                </button>
                <button
                  type="button"
                  onClick={handleInstagramShare}
                  disabled={instagramSharing}
                  className="flex flex-col items-center justify-center gap-2 rounded-[20px] border border-pink-100 bg-gradient-to-br from-fuchsia-500 via-pink-500 to-orange-400 py-5 text-white active:scale-[0.98]"
                >
                  <Share2 size={28} />
                  <span className="text-[13px] font-black">{instagramSharing ? '이미지 만드는 중' : '인스타로 공유하기'}</span>
                </button>
              </div>
              <button
                type="button"
                onClick={() => setShowShareSheet(false)}
                className="mt-3 w-full rounded-[18px] bg-slate-100 py-3 text-[13px] font-bold text-slate-500 active:scale-[0.98]"
              >
                닫기
              </button>
            </motion.div>
          </>
        )}
      </AnimatePresence>

      <QrScannerSheet open={showScanner} raidId={id!} onClose={() => setShowScanner(false)} onSuccess={handleVerifySuccess} />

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
        initialShareOptions={qrCertShareOnly}
        onClose={() => {
          setVerifyResult(null)
          setQrCertShareOnly(false)
        }}
      />

      <LiveTrashPhotoSheet
        selected={selectedTrashType}
        photos={liveTrashPhotosQuery.data?.photos ?? []}
        loading={liveTrashPhotosQuery.isLoading}
        onClose={() => setSelectedTrashType(null)}
      />

      <ChatSheet open={showChat} raid={raid} onClose={() => setShowChat(false)} />
    </div>
  )
}

function LiveTrashStatsCard({
  stats,
  lastDetectedClassId,
  isRealtime,
  onSelectType,
}: {
  stats: RaidLiveTrashStats
  lastDetectedClassId: number | null
  isRealtime: boolean
  onSelectType: (item: RaidLiveTrashTypeCount) => void
}) {
  const topItems = stats.collectionByType.slice(0, 4)
  const maxCount = Math.max(1, ...topItems.map((item) => item.count))
  const palette = [
    {
      bar: 'from-emerald-200/75 via-emerald-100/70',
      bubble: 'bg-emerald-600 shadow-[0_10px_24px_rgba(16,185,129,0.24)]',
    },
    {
      bar: 'from-sky-200/75 via-sky-100/70',
      bubble: 'bg-sky-600 shadow-[0_10px_24px_rgba(14,165,233,0.24)]',
    },
    {
      bar: 'from-amber-200/75 via-amber-100/70',
      bubble: 'bg-amber-500 shadow-[0_10px_24px_rgba(245,158,11,0.24)]',
    },
    {
      bar: 'from-fuchsia-200/70 via-fuchsia-100/65',
      bubble: 'bg-fuchsia-600 shadow-[0_10px_24px_rgba(192,38,211,0.22)]',
    },
  ]

  return (
    <motion.div
      variants={fadeUp}
      initial="hidden"
      animate="visible"
      custom={2}
      className="mx-4 mb-3 mt-3 overflow-hidden rounded-[28px] border border-emerald-100/70 bg-white/58 p-5 shadow-[0_18px_44px_rgba(15,118,110,0.07)] backdrop-blur-xl"
    >
      <div className="mb-4 flex items-start justify-between gap-3">
        <div>
          <p className="flex items-center gap-2 text-[15px] font-black tracking-[-0.03em] text-slate-900">
            <Recycle size={17} className="text-emerald-600" />
            실시간 발견 현황
          </p>
          <p className="mt-1 text-[11px] font-bold text-slate-400">누적 종류별 발견량</p>
        </div>
        <div className="flex min-w-[72px] flex-col items-center rounded-[18px] bg-emerald-50 px-3 py-2 text-center">
          <p className="text-[20px] font-black leading-none text-emerald-700">{stats.totalCount}</p>
          <p className="mt-1 text-[10px] font-extrabold text-emerald-600">총 수거</p>
        </div>
      </div>

      {topItems.length === 0 ? (
        <div className="flex min-h-[98px] flex-col items-center justify-center rounded-[22px] border border-dashed border-emerald-100 bg-white/54 text-center">
          <Trash2 size={22} className="mb-2 text-emerald-300" />
          <p className="text-[13px] font-extrabold text-slate-500">아직 수거된 쓰레기가 없어요</p>
          <p className="mt-1 text-[11px] font-bold text-slate-400">첫 감지가 들어오면 바로 올라옵니다</p>
        </div>
      ) : (
        <div className="space-y-2.5">
          {topItems.map((item, index) => {
            const active = item.classId === lastDetectedClassId
            const width = `${Math.max(10, (item.count / maxCount) * 100)}%`
            const color = palette[index % palette.length]
            return (
              <button
                key={item.classId}
                type="button"
                onClick={() => onSelectType(item)}
                className="relative w-full overflow-hidden rounded-[20px] bg-white/62 px-3.5 py-3 text-left transition active:scale-[0.99]"
              >
                <motion.div
                  className={`absolute inset-y-0 left-0 rounded-[20px] bg-gradient-to-r ${color.bar} to-transparent`}
                  initial={false}
                  animate={{ width }}
                  transition={{ duration: 0.45, ease: 'easeOut' }}
                />
                <div className="relative z-10 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="truncate text-[13px] font-black text-slate-800">{item.label}</p>
                    <p className="mt-0.5 text-[10px] font-bold text-slate-400">{item.className}</p>
                  </div>
                  <motion.div
                    key={`${item.classId}-${item.count}`}
                    initial={active ? { y: -22, scale: 0.72, opacity: 0 } : false}
                    animate={{ y: 0, scale: 1, opacity: 1 }}
                    transition={{ type: 'spring', stiffness: 520, damping: 24 }}
                    className={`flex h-10 min-w-10 items-center justify-center rounded-full px-3 text-[15px] font-black text-white ${color.bubble}`}
                  >
                    {item.count}
                  </motion.div>
                </div>
              </button>
            )
          })}
        </div>
      )}

      <div className="mt-3 flex items-center gap-2 text-[10px] font-bold text-slate-400">
        <span className={`h-2 w-2 rounded-full ${isRealtime ? 'bg-emerald-400' : 'bg-slate-300'}`} />
        {isRealtime ? '실시간 연결 중' : '현재 누적값 표시 중'}
      </div>
    </motion.div>
  )
}

function LiveTrashPhotoSheet({
  selected,
  photos,
  loading,
  onClose,
}: {
  selected: RaidLiveTrashTypeCount | null
  photos: RaidLiveTrashPhotoResponse['photos']
  loading: boolean
  onClose: () => void
}) {
  return (
    <AnimatePresence>
      {selected && (
        <>
          <motion.button
            type="button"
            className="fixed inset-0 z-40 bg-slate-950/35 backdrop-blur-[2px]"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={onClose}
            aria-label="닫기"
          />
          <motion.div
            className="fixed inset-x-0 bottom-0 z-50 mx-auto max-h-[74vh] max-w-[430px] overflow-hidden rounded-t-[28px] border border-white/70 bg-[#f8fffc] shadow-[0_-18px_60px_rgba(15,23,42,0.18)]"
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 380, damping: 34 }}
          >
            <div className="sticky top-0 z-10 flex items-center justify-between border-b border-emerald-50 bg-[#f8fffc]/92 px-5 py-4 backdrop-blur-xl">
              <div>
                <p className="text-[16px] font-black text-slate-900">{selected.label} 사진</p>
                <p className="mt-0.5 text-[11px] font-bold text-slate-400">실시간 수거 현장 이미지</p>
              </div>
              <button
                type="button"
                onClick={onClose}
                className="flex h-10 w-10 items-center justify-center rounded-full bg-white text-slate-500 shadow-sm"
                aria-label="닫기"
              >
                <XCircle size={20} />
              </button>
            </div>

            <div className="max-h-[calc(74vh-74px)] overflow-y-auto px-5 py-4">
              {loading ? (
                <div className="grid grid-cols-2 gap-3">
                  {Array.from({ length: 4 }).map((_, index) => (
                    <div key={index} className="aspect-square animate-pulse rounded-[20px] bg-emerald-50" />
                  ))}
                </div>
              ) : photos.length === 0 ? (
                <div className="flex min-h-[180px] flex-col items-center justify-center rounded-[22px] border border-dashed border-emerald-100 bg-white/70 text-center">
                  <Trash2 size={24} className="mb-2 text-emerald-300" />
                  <p className="text-[13px] font-extrabold text-slate-500">아직 사진이 없어요</p>
                  <p className="mt-1 text-[11px] font-bold text-slate-400">수거 사진이 업로드되면 여기에 표시됩니다</p>
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-3 pb-4">
                  {photos.map((photo) => (
                    <div key={photo.detectionId} className="overflow-hidden rounded-[20px] bg-white shadow-[0_12px_30px_rgba(15,23,42,0.08)]">
                      <img
                        src={photo.imageUrl}
                        alt={`${selected.label} 수거 사진`}
                        className="aspect-square w-full object-cover"
                        loading="lazy"
                      />
                    </div>
                  ))}
                </div>
              )}
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}

function SmallActionButton({
  icon,
  label,
  onClick,
  disabled,
  danger,
}: {
  icon: React.ReactNode
  label: string
  onClick?: () => void
  disabled?: boolean
  danger?: boolean
}) {
  return (
    <motion.button
      whileTap={{ scale: 0.97 }}
      onClick={onClick}
      disabled={disabled}
      className={`rounded-[20px] border py-3 text-[13px] font-extrabold backdrop-blur-xl disabled:opacity-70 ${
        danger
          ? 'border-red-100 bg-red-50 text-red-600'
          : 'border-white/60 bg-white/74 text-slate-700 shadow-[0_10px_24px_rgba(15,23,42,0.05)]'
      }`}
    >
      <span className="flex items-center justify-center gap-1.5">
        {icon}
        {label}
      </span>
    </motion.button>
  )
}

const RAID_PIN_HTML = `
  <div style="position:relative;width:38px;height:46px">
    <div style="
      position:absolute;left:50%;bottom:4px;
      width:30px;height:30px;border-radius:50% 50% 50% 0;
      background:linear-gradient(135deg,#10B981,#0EA5E9);
      transform:translateX(-50%) rotate(-45deg);
      transform-origin:center;
      border:3px solid #fff;
      box-shadow:0 12px 24px rgba(15,118,110,.28),0 0 0 8px rgba(16,185,129,.16);
    ">
      <div style="
        position:absolute;left:50%;top:50%;
        width:9px;height:9px;border-radius:50%;
        background:#fff;transform:translate(-50%,-50%);
      "></div>
    </div>
    <div style="
      position:absolute;left:50%;bottom:0;
      width:16px;height:5px;border-radius:999px;
      background:rgba(15,23,42,.18);
      transform:translateX(-50%);
      filter:blur(1px);
    "></div>
  </div>
`

function RaidLocationMap({ raid, compact = false }: { raid: Raid; compact?: boolean }) {
  const containerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<any>(null)
  const markerRef = useRef<any>(null)
  const [loadState, setLoadState] = useState<'loading' | 'ready' | 'error'>('loading')

  const hasLocation = Number.isFinite(raid.lat) && Number.isFinite(raid.lng) && raid.lat !== 0 && raid.lng !== 0

  useEffect(() => {
    if (!hasLocation) {
      setLoadState('error')
      return
    }

    if (!isKakaoKeySet()) {
      setLoadState('error')
      return
    }

    let cancelled = false
    loadKakaoBasicMap()
      .then(() => {
        if (cancelled || !containerRef.current) return
        const center = new window.kakao.maps.LatLng(raid.lat, raid.lng)

        if (!mapRef.current) {
          mapRef.current = new window.kakao.maps.Map(containerRef.current, {
            center,
            level: 4,
          })
        } else {
          mapRef.current.setCenter(center)
        }

        if (markerRef.current) markerRef.current.setMap(null)
        markerRef.current = new window.kakao.maps.CustomOverlay({
          position: center,
          content: RAID_PIN_HTML,
          xAnchor: 0.5,
          yAnchor: 1,
        })
        markerRef.current.setMap(mapRef.current)

        requestAnimationFrame(() => {
          if (!mapRef.current) return
          mapRef.current.relayout()
          mapRef.current.setCenter(center)
        })
        window.setTimeout(() => {
          if (!mapRef.current) return
          mapRef.current.relayout()
          mapRef.current.setCenter(center)
        }, 250)

        setLoadState('ready')
      })
      .catch(() => setLoadState('error'))

    return () => {
      cancelled = true
      if (markerRef.current) {
        markerRef.current.setMap(null)
        markerRef.current = null
      }
    }
  }, [hasLocation, raid.lat, raid.lng])

  const moveToRaidLocation = () => {
    if (!mapRef.current || !hasLocation) return
    const center = new window.kakao.maps.LatLng(raid.lat, raid.lng)
    mapRef.current.setCenter(center)
    mapRef.current.setLevel(4)
  }

  return (
    <div
      className={`overflow-hidden border border-white/65 bg-white/70 shadow-[0_18px_44px_rgba(15,118,110,0.10)] backdrop-blur-xl ${
        compact ? 'rounded-[20px]' : 'rounded-[30px]'
      }`}
    >
      {!compact && <div className={`flex items-center justify-between ${compact ? 'px-3.5 py-2.5' : 'px-4 py-3.5'}`}>
        <div>
          <p className="text-[15px] font-black tracking-[-0.03em] text-slate-900">플로깅 위치</p>
          <p className="mt-0.5 max-w-[230px] truncate text-[12px] font-semibold text-slate-500">{raid.location}</p>
        </div>
        <button
          onClick={moveToRaidLocation}
          disabled={loadState !== 'ready'}
          className="rounded-full bg-emerald-50 px-3 py-2 text-[11px] font-extrabold text-emerald-700 disabled:opacity-45"
        >
          위치 보기
        </button>
      </div>}

      <div className={`relative overflow-hidden bg-emerald-50/70 ${compact ? 'h-[clamp(112px,24vh,168px)]' : 'h-[clamp(150px,30vh,210px)]'}`}>
        <div ref={containerRef} className="h-full w-full" />
        <div className="pointer-events-none absolute inset-0 z-[1] bg-[radial-gradient(circle_at_22%_12%,rgba(34,197,94,0.10),transparent_34%)]" />
        {loadState !== 'ready' && (
          <div className="absolute inset-0 z-[2] flex items-center justify-center bg-white/78 backdrop-blur-sm">
            <p className="px-5 text-center text-[12px] font-bold text-slate-400">
              {hasLocation ? '지도를 불러오는 중입니다' : '저장된 위치 좌표가 없습니다'}
            </p>
          </div>
        )}
      </div>
    </div>
  )
}

function ParticipantActionButton({
  primaryLabel,
  onPrimaryClick,
  primaryDisabled,
  onChatClick,
  danger,
  verified,
  secondaryLabel,
  secondaryIcon,
  onSecondaryClick,
  secondaryDisabled,
}: {
  primaryLabel: string
  onPrimaryClick: () => void
  primaryDisabled?: boolean
  onChatClick: () => void
  danger?: boolean
  verified?: boolean
  secondaryLabel?: string
  secondaryIcon?: ReactNode
  onSecondaryClick?: () => void
  secondaryDisabled?: boolean
}) {
  return (
    <div className="space-y-2.5">
      <div className="grid grid-cols-[1fr_92px] gap-2.5">
        <motion.button
          whileTap={{ scale: 0.97 }}
          onClick={onPrimaryClick}
          disabled={primaryDisabled}
          className={`rounded-[22px] py-3.5 text-[14px] font-extrabold transition-colors disabled:opacity-70 ${
            verified
              ? 'bg-white/72 text-emerald-700 shadow-[0_12px_28px_rgba(15,23,42,0.05)]'
              : danger
                ? 'bg-red-50 text-red-600'
                : 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
          }`}
        >
          {primaryLabel}
        </motion.button>
        <SmallActionButton onClick={onChatClick} icon={<MessageCircle size={15} />} label="채팅" />
      </div>
      {secondaryLabel && onSecondaryClick && (
        <motion.button
          whileTap={{ scale: 0.97 }}
          onClick={onSecondaryClick}
          disabled={secondaryDisabled}
          className="flex w-full items-center justify-center gap-2 rounded-[20px] bg-[#FEE500] py-3 text-[13px] font-black text-[#371D1E] shadow-[0_12px_26px_rgba(15,23,42,0.06)] transition-transform disabled:opacity-60"
        >
          {secondaryIcon}
          {secondaryLabel}
        </motion.button>
      )}
    </div>
  )
}

export function UnusedParticipantActionButton({
  primaryLabel,
  onPrimaryClick,
  primaryDisabled,
  onChatClick,
  danger,
  verified,
  secondaryLabel: _secondaryLabel,
  secondaryIcon: _secondaryIcon,
  onSecondaryClick: _onSecondaryClick,
  secondaryDisabled: _secondaryDisabled,
}: {
  primaryLabel: string
  onPrimaryClick: () => void
  primaryDisabled?: boolean
  onChatClick: () => void
  danger?: boolean
  verified?: boolean
  secondaryLabel?: string
  secondaryIcon?: ReactNode
  onSecondaryClick?: () => void
  secondaryDisabled?: boolean
}) {
  return (
    <div className="space-y-2.5">
      <div className="grid grid-cols-[1fr_92px] gap-2.5">
      <motion.button
        whileTap={{ scale: 0.97 }}
        onClick={onPrimaryClick}
        disabled={primaryDisabled}
        className={`rounded-[22px] py-3.5 text-[14px] font-extrabold transition-colors disabled:opacity-70 ${
          verified
            ? 'bg-white/72 text-emerald-700 shadow-[0_12px_28px_rgba(15,23,42,0.05)]'
            : danger
              ? 'bg-red-50 text-red-600'
              : 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
        }`}
      >
        {primaryLabel}
      </motion.button>
      <SmallActionButton onClick={onChatClick} icon={<MessageCircle size={15} />} label="채팅" />
      </div>
    </div>
  )
}
