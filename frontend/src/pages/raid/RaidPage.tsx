import { useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { Check, Info, MapPin, Plus } from 'lucide-react'
import { participationApi } from '@/api/participation'
import { userApi } from '@/api/user'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import BottomSheet from '@/components/common/BottomSheet'
import LoginPromptSheet from '@/components/common/LoginPromptSheet'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import PloggingLocationMap from '@/components/record/PloggingLocationMap'
import type { PagedResponse, Raid, RaidType, VerifyResponse } from '@/types'
import type { ParticipationHistoryItem } from '@/types/participation'
import { getCalendarDayDiff, isTodayDate } from '@/utils/format'
import { CANCEL_CUTOFF_HOURS, HOST_START_WINDOW_MINUTES, canCancelBeforeStart, getStartCountdownLabel, isRaidDelayed, isRaidExpired } from '@/utils/raidTiming'
import { useLiveNow } from '@/hooks/useLiveNow'
import backgroundPng from '@/assets/background.png'
import turtleDefaultImage from '@/assets/turtle_default.png'
import { raidApi } from '@/api/raid'
import type { UserProfileResponse } from '@/types'

function dDay(d: string) {
  const diff = getCalendarDayDiff(d)
  if (diff < 0) return '일정 지남'
  if (diff === 0) return '오늘'
  return getStartCountdownLabel(d)
}

function getRaidStatusBadge(raid: Raid, now = Date.now()) {
  if (raid.status === 'ACTIVE') {
    return {
      label: '진행 중',
      className: 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-100',
    }
  }

  if (isRaidDelayed(raid, now)) {
    return {
      label: '지연됨',
      className: 'bg-amber-50 text-amber-700 ring-1 ring-amber-100',
    }
  }

  return {
    label: `예정 · 시작까지 ${getStartCountdownLabel(raid.scheduledAt, now)}`,
    className: 'bg-sky-50 text-sky-700 ring-1 ring-sky-100',
  }
}

function formatTime(d: string) {
  return new Date(d).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', hour12: false })
}

function formatDate(d: string) {
  const date = new Date(d)
  return `${(date.getMonth() + 1).toString().padStart(2, '0')}.${date.getDate().toString().padStart(2, '0')}`
}

function formatDayTime(d: string) {
  return `${isTodayDate(d) ? '오늘' : formatDate(d)} ${formatTime(d)}`
}

function buildFallbackRaid(item: ParticipationHistoryItem): Raid {
  return {
    raidId: item.raidId,
    raidType: item.raid.type as RaidType,
    title: item.raid.title,
    description: '',
    location: '',
    lat: 0,
    lng: 0,
    status: item.raid.status as Raid['status'],
    scheduledAt: item.appliedAt,
    startedAt: null,
    endsAt: null,
    targetCount: 0,
    participantCount: 0,
    collectedCount: 0,
    uncollectedCount: 0,
    expired: false,
  }
}

function buildCompletedRecordRoute(raid: Raid) {
  return raid.raidType === 'OFFICIAL'
    ? buildRoute.recordDetail(raid.raidId)
    : buildRoute.userRecord(raid.raidId)
}

const MY_RAID_ROUTE = `${ROUTES.RAID}?tab=mine`

function formatEarnedPoints(earnedPoints: number | null | undefined) {
  if (earnedPoints == null || earnedPoints <= 0) return null
  return `+${earnedPoints}점 획득`
}

const fadeIn = {
  hidden: { opacity: 0, y: 12 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.05, duration: 0.35 },
  }),
}

function RaidCard({
  raid,
  type,
  isHost,
  isApplied,
  onDetail,
  onApply,
  onQR,
}: {
  raid: Raid
  type: RaidType
  isHost: boolean
  isApplied: boolean
  onDetail: () => void
  onApply: () => void
  onQR: () => void
}) {
  const isActive = raid.status === 'ACTIVE'
  const isDelayed = isRaidDelayed(raid)
  const statusBadge = getRaidStatusBadge(raid)
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0

  return (
    <div
      onClick={onDetail}
      className={`cursor-pointer rounded-[24px] border p-4 backdrop-blur-lg transition-all active:scale-[0.98] ${
        isActive
          ? 'border-white/50 bg-white/64 shadow-[0_20px_42px_rgba(15,118,110,0.12)]'
          : 'border-white/45 bg-white/56 shadow-[0_18px_40px_rgba(15,23,42,0.08)] hover:-translate-y-0.5'
      }`}
    >
      <div className="mb-2 flex items-center gap-2">
        <span
          className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${statusBadge.className}`}
        >
          {isActive || isDelayed ? statusBadge.label : `예정 · ${dDay(raid.scheduledAt)}`}
        </span>
        {type === 'CITIZEN' && raid.hostNickname && (
          <span className="ml-auto text-[10px] font-semibold text-slate-400">by {raid.hostNickname}</span>
        )}
      </div>

      <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
      <p className="mb-3 text-[11px] font-semibold text-slate-500">
        <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
        {isActive && raid.startedAt ? formatDayTime(raid.startedAt) : `${formatDate(raid.scheduledAt)} ${formatTime(raid.scheduledAt)}`}
      </p>

      <div className="mb-1.5 h-[6px] overflow-hidden rounded-full bg-slate-200/70">
        <motion.div
          className={`h-full rounded-full ${
            isActive
              ? 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500'
              : 'bg-gradient-to-r from-emerald-300 to-sky-300'
          }`}
          initial={{ width: 0 }}
          animate={{ width: `${progress}%` }}
          transition={{ duration: 0.8, ease: 'easeOut' }}
        />
      </div>
      <div className="mb-3 flex justify-between text-[10px] font-semibold text-slate-500">
        <span>참여자 {raid.participantCount}명</span>
        <span>목표 {raid.targetCount}명</span>
      </div>

      <div className="flex gap-2" onClick={(e) => e.stopPropagation()}>
        {isActive ? (
          <button
            onClick={onQR}
            className="flex-1 rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-2.5 text-[12px] font-bold text-white shadow-[0_12px_24px_rgba(16,185,129,0.24)]"
          >
            {isHost ? 'QR 보기' : 'QR 인증'}
          </button>
        ) : (
          <button
            onClick={onApply}
            disabled={isApplied || isHost}
            className={`flex-1 rounded-2xl py-2.5 text-[12px] font-bold ${
              isApplied || isHost
                ? 'bg-slate-100 text-slate-400'
                : 'border border-white/45 bg-white/75 text-slate-600'
            }`}
          >
            {isHost ? '주최 중' : isApplied ? '참여 신청 완료' : '참여 신청하기'}
          </button>
        )}
        <button
          onClick={onDetail}
          className="flex-1 rounded-2xl border border-white/45 bg-white/55 py-2.5 text-[12px] font-bold text-slate-600"
        >
          상세 보기 →
        </button>
      </div>
    </div>
  )
}

function ApplyToast({ show }: { show: boolean }) {
  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 0, y: 30 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 30 }}
          className="absolute bottom-24 left-0 right-0 z-50 mx-auto flex w-fit items-center gap-2 rounded-full bg-gray-800 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
        >
          <Check size={16} className="text-primary-400" />
          참여 신청이 완료됐어요!
        </motion.div>
      )}
    </AnimatePresence>
  )
}

function CancelToast({ show }: { show: boolean }) {
  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 0, y: 30 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 30 }}
          className="absolute bottom-24 left-0 right-0 z-50 mx-auto flex w-fit items-center gap-2 rounded-full bg-gray-800 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
        >
          <Check size={16} className="text-primary-400" />
          신청 취소가 완료됐어요!
        </motion.div>
      )}
    </AnimatePresence>
  )
}

function CancelConfirmModal({
  open,
  title,
  isPending,
  onCancel,
  onConfirm,
}: {
  open: boolean
  title: string
  isPending: boolean
  onCancel: () => void
  onConfirm: () => void
}) {
  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 bg-black/45"
            onClick={onCancel}
          />
          <div className="fixed inset-0 z-50 flex items-center justify-center px-5">
            <motion.div
              initial={{ opacity: 0, y: 20, scale: 0.97 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 20, scale: 0.97 }}
              transition={{ type: 'spring', stiffness: 360, damping: 30 }}
              className="w-full max-w-[340px] rounded-[28px] border border-white/45 bg-white/88 p-5 shadow-[0_30px_80px_rgba(15,23,42,0.18)] backdrop-blur-xl"
            >
              <p className="mb-2 text-center text-[15px] font-extrabold text-slate-900">신청을 취소할까요?</p>
              <p className="mb-5 text-center text-[12px] font-medium leading-relaxed text-slate-500">
                {title}
                <br />
                참여 신청이 취소됩니다.
              </p>
              <div className="grid grid-cols-2 gap-2">
                <button
                  onClick={onCancel}
                  className="rounded-2xl bg-slate-100 py-3 text-[13px] font-bold text-slate-600"
                  disabled={isPending}
                >
                  닫기
                </button>
                <button
                  onClick={onConfirm}
                  className="rounded-2xl bg-red-500 py-3 text-[13px] font-bold text-white disabled:opacity-60"
                  disabled={isPending}
                >
                  {isPending ? '취소 중...' : '신청 취소'}
                </button>
              </div>
            </motion.div>
          </div>
        </>
      )}
    </AnimatePresence>
  )
}

function CleanupPolicySheet({ open, onClose }: { open: boolean; onClose: () => void }) {
  return (
    <BottomSheet isOpen={open} onClose={onClose} title="플로깅 정책 안내">
      <div className="space-y-4 px-5 py-5 text-[13px] leading-relaxed text-slate-600">
        <section className="rounded-2xl bg-slate-50 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">플로깅 상태</p>
          <p className="mt-2">시작 전에는 예정된 플로깅으로 보여요.</p>
          <p className="mt-1">주최자가 시작하면 진행 중으로 바뀌고, 참여자는 QR로 인증할 수 있어요.</p>
          <p className="mt-1">시작 시간이 지났는데 아직 시작하지 않으면 지연된 플로깅으로 표시돼요.</p>
          <p className="mt-1">종료 시간이 지난 플로깅은 목록에서 자동으로 사라져요.</p>
        </section>

        <section className="rounded-2xl bg-emerald-50/70 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">주최자 안내</p>
          <p className="mt-2">시작 버튼은 시작 {HOST_START_WINDOW_MINUTES}분 전부터 사용할 수 있어요.</p>
          <p className="mt-1">플로깅 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.</p>
          <p className="mt-1">플로깅을 시작하면 참여 인증용 QR이 만들어져요.</p>
          <p className="mt-1">플로깅을 종료하면 QR은 더 이상 사용할 수 없어요.</p>
        </section>

        <section className="rounded-2xl bg-sky-50/70 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">참여자 안내</p>
          <p className="mt-2">참여 신청 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.</p>
          <p className="mt-1">진행 중인 플로깅에서는 주최자가 보여주는 QR로 참여를 인증해요.</p>
          <p className="mt-1">QR이 새로 발급되면 이전 QR은 사용할 수 없어요.</p>
        </section>
      </div>
    </BottomSheet>
  )
}

function EmptyState({
  imageSrc,
}: {
  imageSrc?: string
}) {
  return (
    <div className="overflow-hidden rounded-[24px] border border-white/40 bg-white/50 p-0 text-center shadow-[0_12px_28px_rgba(15,23,42,0.05)] backdrop-blur-lg">
      {imageSrc && (
        <img
          src={imageSrc}
          alt=""
          className="mx-auto h-[148px] w-full translate-y-2 scale-[2] object-contain object-center"
        />
      )}
    </div>
  )
}

export default function RaidPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const queryClient = useQueryClient()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const currentUserId = useAuthStore((s) => s.user?.userId)
  const storedUserRole = useAuthStore((s) => s.user?.role)
  const { data: currentUserProfile } = useQuery<UserProfileResponse>({
    queryKey: ['user', 'me'],
    queryFn: () => userApi.getMe().then((r) => r.data),
    enabled: isLoggedIn,
    staleTime: 30_000,
  })
  const effectiveUserRole = currentUserProfile?.role ?? storedUserRole ?? null
  const isAdmin = effectiveUserRole === 'ADMIN' || effectiveUserRole === 'SUPER_ADMIN'

  const initialTab = searchParams.get('tab')
  const [tab, setTab] = useState<'official' | 'user' | 'mine'>(
    initialTab === 'user' || initialTab === 'mine' ? initialTab : 'official',
  )
  const [mineTypeFilter, setMineTypeFilter] = useState<{ OFFICIAL: boolean; CITIZEN: boolean }>({
    OFFICIAL: true,
    CITIZEN: true,
  })
  const [showApplyToast, setShowApplyToast] = useState(false)
  const [showCancelToast, setShowCancelToast] = useState(false)
  const [showPolicySheet, setShowPolicySheet] = useState(false)
  const [showCreateLoginPrompt, setShowCreateLoginPrompt] = useState(false)
  const [scanTarget, setScanTarget] = useState<{ raidId: string; raidType: RaidType } | null>(null)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [cancelTarget, setCancelTarget] = useState<{ raidId: string; raidType: RaidType; title: string } | null>(null)
  const now = useLiveNow(30_000)

  function resetListScroll() {
    window.scrollTo({ top: 0, behavior: 'auto' })
    document.querySelector('main')?.scrollTo({ top: 0, behavior: 'auto' })
    scrollRef.current?.scrollTo({ top: 0, behavior: 'auto' })
    requestAnimationFrame(() => {
      window.scrollTo({ top: 0, behavior: 'auto' })
      document.querySelector('main')?.scrollTo({ top: 0, behavior: 'auto' })
      scrollRef.current?.scrollTo({ top: 0, behavior: 'auto' })
    })
  }

  function updateTab(nextTab: 'official' | 'user' | 'mine') {
    setTab(nextTab)
    resetListScroll()
    const next = new URLSearchParams()
    if (nextTab !== 'official') next.set('tab', nextTab)
    setSearchParams(next, { replace: true })
  }

  function raidListRoute(sourceTab = tab) {
    return sourceTab === 'official' ? ROUTES.RAID : `${ROUTES.RAID}?tab=${sourceTab}`
  }

  function openRaidDetail(raidId: string, sourceTab = tab) {
    navigate(buildRoute.raidDetail(raidId), {
      state: { from: raidListRoute(sourceTab) },
    })
  }

  const applyMutation = useMutation({
    mutationFn: ({ raidId }: { raidId: string; raidType: RaidType }) =>
      participationApi.apply(raidId).then((r) => r.data),
    onSuccess: (data, variables) => {
      queryClient.setQueryData(['participation', String(variables.raidId)], data)
      setShowApplyToast(true)
      setTimeout(() => setShowApplyToast(false), 2500)
      queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
      queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
      queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
      updateTab('mine')
    },
  })

  const cancelApplyMutation = useMutation({
    mutationFn: async ({ raidId }: { raidId: string; raidType: RaidType }) => {
      const { data } = await participationApi.getMyHistory({ size: 100 })
      const target = data.items.find((p) => String(p.raidId) === String(raidId) && p.status === 'APPLIED')
      if (!target) throw new Error('no active participation')
      await participationApi.cancel(target.id)
      return { raidId, participationId: target.id }
    },
    onSuccess: (result) => {
      queryClient.removeQueries({ queryKey: ['participation', String(result.raidId)] })
      setCancelTarget(null)
      setShowCancelToast(true)
      setTimeout(() => setShowCancelToast(false), 2500)
      queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
    },
  })

  function handleApply(raidId: string, raidType: RaidType) {
    if (!isLoggedIn) {
      navigate(ROUTES.LOGIN)
      return
    }
    applyMutation.mutate({ raidId, raidType })
  }

  function handleCancelRequest(raid: Raid) {
    setCancelTarget({ raidId: raid.raidId, raidType: raid.raidType, title: raid.title })
  }

  function handleCancelConfirm() {
    if (!cancelTarget) return
    cancelApplyMutation.mutate({ raidId: cancelTarget.raidId, raidType: cancelTarget.raidType })
  }

  function handleVerifySuccess(result: VerifyResponse) {
    setScanTarget(null)
    setVerifyResult(result)
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me'] })
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'activities'] })
    queryClient.invalidateQueries({ queryKey: ['turtles', 'me', 'badges'] })
    queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
    queryClient.invalidateQueries({ queryKey: ['raids'] })
    queryClient.invalidateQueries({ queryKey: ['user-raids'] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
    queryClient.invalidateQueries({ queryKey: ['participation', 'my-history'] })
  }

  const { data: officialData } = useQuery<PagedResponse<Raid>>({
    queryKey: ['raids', 'all'],
    queryFn: () => raidApi.getOfficialRaids({ page: 0, size: 50 }),
  })
  const { data: userLocationStats } = useQuery({
    queryKey: ['user-raids', 'location-stats'],
    queryFn: () => raidApi.getCitizenLocationStats(),
  })
  const { data: myData } = useQuery({
    queryKey: ['me', 'raids'],
    queryFn: () => participationApi.getMyHistory({ page: 0, size: 100 }).then((r) => r.data),
    enabled: isLoggedIn,
  })
  const { data: createdData } = useQuery({
    queryKey: ['me', 'created-raids'],
    queryFn: () => raidApi.getMyRaids({ page: 0 }),
    enabled: isLoggedIn,
  })

  const officialRaids = officialData?.items ?? []
  const userRaids = userLocationStats?.raids ?? []
  const raidLookup = new Map<string, Raid>([...officialRaids, ...userRaids].map((raid) => [raid.raidId, raid]))
  const myParticipations = myData?.items ?? []
  const appliedRaidIds = new Set(
    myParticipations
      .filter((item) => item.status !== 'CANCELLED')
      .map((item) => item.raidId),
  )
  const createdRaids = createdData?.items ?? []

  type MyRaidItem = {
    raid: Raid
    participationStatus: 'APPLIED' | 'VERIFIED' | 'CANCELLED' | 'COMPLETED' | 'HOST'
    hasResolvedRaid: boolean
    earnedPoints: number | null
    rewardDescription: string | null
  }

  const participatedItems: MyRaidItem[] = myParticipations.map((item) => {
    const resolvedRaid = raidLookup.get(item.raidId)
    return {
      raid: resolvedRaid ?? buildFallbackRaid(item),
      participationStatus: item.status,
      hasResolvedRaid: !!resolvedRaid,
      earnedPoints: item.earnedPoints,
      rewardDescription: item.description,
    }
  })
  const createdItems: MyRaidItem[] = createdRaids
    .filter((r) => !myParticipations.some((p) => p.raidId === r.raidId))
    .map((raid) => ({ raid, participationStatus: 'HOST' as const, hasResolvedRaid: true, earnedPoints: null, rewardDescription: null }))
  const allMyItems: MyRaidItem[] = [...participatedItems, ...createdItems]

  const upcomingMyRaids = allMyItems
    .filter((item) => item.hasResolvedRaid)
    .filter(({ raid }) => mineTypeFilter[raid.raidType])
    .filter(({ raid }) => !isRaidExpired(raid))
    .filter(({ raid, participationStatus }) =>
      (raid.status === 'ACTIVE' || raid.status === 'SCHEDULED')
      && participationStatus !== 'CANCELLED'
      && participationStatus !== 'COMPLETED',
    )
  const delayedMyRaids = upcomingMyRaids.filter(({ raid }) => raid.status === 'SCHEDULED' && isRaidDelayed(raid, now))
  const scheduledMyRaids = upcomingMyRaids.filter(({ raid }) => raid.status === 'SCHEDULED' && !isRaidDelayed(raid, now))
  const activeMyRaids = upcomingMyRaids.filter(({ raid }) => raid.status === 'ACTIVE')
  const visibleUpcomingMyRaidCount = activeMyRaids.length + delayedMyRaids.length + scheduledMyRaids.length
  const completedMyRaids = allMyItems
    .filter(({ raid }) => mineTypeFilter[raid.raidType])
    .filter(({ raid, participationStatus }) => raid.status === 'COMPLETED' || participationStatus === 'COMPLETED')

  const visibleOfficialRaids = officialRaids.filter((r) => !isRaidExpired(r))
  const visibleUserRaids = userRaids.filter((r) => !isRaidExpired(r))
  const activeOfficial = visibleOfficialRaids.filter((r) => r.status === 'ACTIVE')
  const delayedOfficial = visibleOfficialRaids.filter((r) => r.status === 'SCHEDULED' && isRaidDelayed(r, now))
  const scheduledOfficial = visibleOfficialRaids.filter((r) => r.status === 'SCHEDULED' && !isRaidDelayed(r, now))
  const endedOfficial = officialRaids
    .filter((r) => r.status === 'COMPLETED')
    .sort((a, b) => Date.parse(b.scheduledAt) - Date.parse(a.scheduledAt))
  const activeUser = visibleUserRaids.filter((r) => r.status === 'ACTIVE')
  const delayedUser = visibleUserRaids.filter((r) => r.status === 'SCHEDULED' && isRaidDelayed(r, now))
  const scheduledUser = visibleUserRaids.filter((r) => r.status === 'SCHEDULED' && !isRaidDelayed(r, now))
  const mappableUserRaids = [...activeUser, ...delayedUser, ...scheduledUser]
  const hotUserRaids = (userLocationStats?.hotRaids ?? [...mappableUserRaids])
    .sort((a, b) => b.participantCount - a.participantCount || Date.parse(a.scheduledAt) - Date.parse(b.scheduledAt))
    .slice(0, 2)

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

      <div ref={scrollRef} className="relative z-10 flex-1 overflow-y-auto pb-24">
        <section className="px-5 pt-7">
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, ease: 'easeOut' }}
            className="relative min-h-[130px] overflow-hidden rounded-[30px] border border-white/65 bg-white/78 px-5 py-3.5 shadow-[0_18px_42px_rgba(15,118,110,0.10)] backdrop-blur-xl"
          >
            <div className="absolute inset-0 bg-[radial-gradient(circle_at_18%_18%,rgba(255,255,255,0.82),transparent_34%),linear-gradient(135deg,rgba(236,253,245,0.86),rgba(224,242,254,0.68))]" />
            <div className="absolute -right-7 -top-10 h-36 w-36 rounded-full bg-sky-200/35 blur-3xl" />
            <div className="absolute -bottom-12 left-10 h-28 w-28 rounded-full bg-emerald-200/35 blur-3xl" />
            <div className="relative flex min-h-[100px] items-center">
              <div className="min-w-0 flex-1 pr-24">
                <div className="flex items-start gap-2">
                  <p className="text-[26px] font-black leading-[1.2] tracking-[-0.03em] text-slate-900">
                    함께 참여하는
                    <br />
                    플로깅
                  </p>
                  <button
                    type="button"
                    onClick={() => setShowPolicySheet(true)}
                    className="absolute right-0 top-0 z-20 inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-white/70 bg-white/72 text-slate-500 shadow-[0_8px_18px_rgba(15,23,42,0.08)] backdrop-blur-xl transition hover:text-slate-700"
                    aria-label="플로깅 정책 안내 열기"
                  >
                    <Info size={15} />
                  </button>
                </div>
                <p className="mt-2 max-w-[190px] text-[12px] font-bold leading-relaxed text-slate-500">
                  플로깅 일정을 확인해보세요.
                </p>
              </div>
              <div className="pointer-events-none absolute bottom-[-18px] right-[-2px] flex h-[122px] w-[138px] items-center justify-center">
                <div className="absolute inset-1 rounded-full bg-white/50 blur-2xl" />
                <img src={turtleDefaultImage} alt="" className="relative h-[110px] w-[110px] object-contain drop-shadow-[0_22px_30px_rgba(15,118,110,0.20)]" />
              </div>
            </div>
          </motion.div>
        </section>

        <div className="px-4 pt-4">
          <div className="grid grid-cols-3 gap-2 rounded-[24px] border border-white/40 bg-white/50 p-1.5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            {[
              { key: 'official' as const, label: '터틀 플로깅' },
              { key: 'user' as const, label: '에코 플로깅' },
              { key: 'mine' as const, label: '내 플로깅' },
            ].map((t) => (
              <button
                key={t.key}
                onClick={() => {
                  if (t.key === 'mine' && !isLoggedIn) {
                    navigate(ROUTES.LOGIN)
                    return
                  }
                  updateTab(t.key)
                }}
                className={`rounded-[18px] px-3 py-2.5 text-[12px] font-bold transition-all ${
                  tab === t.key
                    ? 'bg-white text-slate-900 shadow-[0_10px_24px_rgba(15,23,42,0.08)]'
                    : 'text-slate-500'
                }`}
              >
                {t.label}
              </button>
            ))}
          </div>
        </div>

        <AnimatePresence mode="wait">
          {tab === 'official' && (
            <motion.div key="official" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} className="space-y-3 px-4 py-4">
              {isAdmin && (
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => navigate(`${ROUTES.RAID_CREATE}?type=OFFICIAL`)}
                  className="w-full rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[13px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]"
                >
                  <Plus size={18} className="mr-1 inline -mt-0.5" />
                  터틀 플로깅 만들기
                </motion.button>
              )}

              {activeOfficial.length > 0 && (
                <section className="space-y-3">
                  <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-emerald-50 px-3 py-1 text-[12px] font-extrabold text-emerald-700">
                    진행 중
                  </h3>
                  {activeOfficial.map((raid, i) => (
                    <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                      <RaidCard
                        raid={raid}
                        type="OFFICIAL"
                        isHost={raid.hostUserId === currentUserId}
                        isApplied={appliedRaidIds.has(raid.raidId)}
                        onDetail={() => openRaidDetail(raid.raidId, 'official')}
                        onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                        onQR={() => openRaidDetail(raid.raidId, 'official')}
                      />
                    </motion.div>
                  ))}
                </section>
              )}

              {delayedOfficial.length > 0 && (
                <section className="rounded-[24px] border border-amber-100/45 bg-amber-50/22 px-3 py-3">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="inline-flex items-center rounded-full border border-amber-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-amber-700 shadow-[0_8px_18px_rgba(245,158,11,0.08)]">
                      지연됨
                    </h3>
                    <span className="rounded-full bg-amber-100/80 px-2.5 py-1 text-[10px] font-bold text-amber-700">
                      {delayedOfficial.length}개
                    </span>
                  </div>
                  <div className="space-y-3">
                    {delayedOfficial.map((raid, i) => (
                      <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={activeOfficial.length + i}>
                        <RaidCard
                          raid={raid}
                          type="OFFICIAL"
                          isHost={raid.hostUserId === currentUserId}
                          isApplied={appliedRaidIds.has(raid.raidId)}
                          onDetail={() => openRaidDetail(raid.raidId, 'official')}
                          onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                          onQR={() => openRaidDetail(raid.raidId, 'official')}
                        />
                      </motion.div>
                    ))}
                  </div>
                </section>
              )}

              {scheduledOfficial.length > 0 && (
                <>
                  <h3 className="mt-2 inline-flex items-center rounded-full border border-sky-200/70 bg-sky-50 px-3 py-1 text-[12px] font-extrabold text-sky-700">
                    예정된 터틀 플로깅
                  </h3>
                  {scheduledOfficial.map((raid, i) => (
                    <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                      <RaidCard
                        raid={raid}
                        type="OFFICIAL"
                        isHost={raid.hostUserId === currentUserId}
                        isApplied={appliedRaidIds.has(raid.raidId)}
                        onDetail={() => openRaidDetail(raid.raidId, 'official')}
                        onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                        onQR={() => openRaidDetail(raid.raidId, 'official')}
                      />
                    </motion.div>
                  ))}
                </>
              )}

              {activeOfficial.length === 0 && delayedOfficial.length === 0 && scheduledOfficial.length === 0 && (
                <EmptyState imageSrc="/not_scheduled.png" />
              )}

              {endedOfficial.length > 0 && (
                <section className="mt-4 rounded-[28px] border border-white/40 bg-white/52 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
                  <h3 className="mb-3 text-[13px] font-extrabold text-slate-900">지난 플로깅</h3>
                  <div className="space-y-2">
                    {endedOfficial.slice(0, 3).map((raid, i) => (
                      <button
                        key={raid.raidId}
                        type="button"
                        onClick={() => navigate(buildCompletedRecordRoute(raid), { state: { from: MY_RAID_ROUTE } })}
                        className={`flex w-full items-center gap-3 rounded-2xl px-1 py-2 text-left ${i > 0 ? 'border-t border-white/45' : ''}`}
                      >
                        <div className="h-2.5 w-2.5 rounded-full bg-emerald-500" />
                        <span className="flex-1 text-[12px] font-semibold text-slate-600">{raid.title}</span>
                        <span className="text-[11px] font-bold text-slate-400">기록 보기 →</span>
                      </button>
                    ))}
                  </div>
                </section>
              )}
            </motion.div>
          )}

          {tab === 'user' && (
            <motion.div key="user" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
              <div className="px-4 pt-4">
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => {
                    if (!isLoggedIn) {
                      setShowCreateLoginPrompt(true)
                      return
                    }
                    navigate(ROUTES.RAID_CREATE)
                  }}
                  className="w-full rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[13px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]"
                >
                  <Plus size={18} className="mr-1 inline -mt-0.5" />
                  에코 플로깅 만들기
                </motion.button>
              </div>

              <PloggingLocationMap
                raids={mappableUserRaids}
                onOpenRaid={(raid) => openRaidDetail(raid.raidId, 'user')}
              />

              <div className="space-y-3 px-4 py-4">
                <div className="flex items-center justify-between px-1">
                  <h3 className="text-[13px] font-extrabold text-slate-900">인기 에코 플로깅</h3>
                  <span className="text-[11px] font-bold text-slate-400">{mappableUserRaids.length}건</span>
                </div>

                {hotUserRaids.length > 0 ? (
                  hotUserRaids.map((raid, i) => (
                    <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                      <RaidCard
                        raid={raid}
                        type="CITIZEN"
                        isHost={raid.hostUserId === currentUserId}
                        isApplied={appliedRaidIds.has(raid.raidId)}
                        onDetail={() => openRaidDetail(raid.raidId, 'user')}
                        onApply={() => handleApply(raid.raidId, 'CITIZEN')}
                        onQR={() => openRaidDetail(raid.raidId, 'user')}
                      />
                    </motion.div>
                  ))
                ) : (
                  <EmptyState imageSrc="/not_scheduled.png" />
                )}

                <button
                  type="button"
                  onClick={() => navigate(ROUTES.RAID_EXPLORE)}
                  className="w-full rounded-[20px] border border-white/55 bg-white/70 py-3 text-[13px] font-extrabold text-emerald-700 shadow-[0_12px_26px_rgba(15,23,42,0.06)] backdrop-blur-xl"
                >
                  플로깅 전체 보기 -&gt;
                </button>

              </div>
            </motion.div>
          )}

          {tab === 'mine' && (
            <motion.div key="mine" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
              <div className="px-4 py-4">
                <div className="mb-4 flex gap-2">
                  {[
                    { key: 'OFFICIAL' as const, label: '터틀 플로깅' },
                    { key: 'CITIZEN' as const, label: '에코 플로깅' },
                  ].map((item) => {
                    const checked = mineTypeFilter[item.key]
                    return (
                      <button
                        key={item.key}
                        onClick={() =>
                          setMineTypeFilter((prev) => ({
                            ...prev,
                            [item.key]: !prev[item.key],
                          }))
                        }
                        className={`flex items-center gap-2 rounded-full border px-3.5 py-2 text-[11px] font-bold transition-all ${
                          checked
                            ? 'border-emerald-200 bg-white/72 text-slate-900 shadow-[0_10px_22px_rgba(15,23,42,0.06)] backdrop-blur-md'
                            : 'border-white/35 bg-white/38 text-slate-400 backdrop-blur-md'
                        }`}
                      >
                        <span
                          className={`h-4.5 w-4.5 rounded-[5px] border ${
                            checked
                              ? 'border-emerald-400 bg-emerald-500 text-white'
                              : 'border-slate-300 bg-white/70 text-transparent'
                          }`}
                        />
                        {item.label}
                      </button>
                    )
                  })}
                </div>

                <section className="rounded-[24px] border border-white/55 bg-white/58 px-3 py-3 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="text-[15px] font-extrabold tracking-[-0.02em] text-slate-950">
                      참여 중인 플로깅
                    </h3>
                    <span className="text-[11px] font-extrabold text-slate-500">
                      {visibleUpcomingMyRaidCount}개
                    </span>
                  </div>
                  {visibleUpcomingMyRaidCount > 0 ? (
                    <>
                      {activeMyRaids.map(({ raid, participationStatus }, i) => (
                      <motion.div
                        key={raid.raidId}
                        variants={fadeIn}
                        initial="hidden"
                        animate="visible"
                        custom={i}
                        onClick={() => openRaidDetail(raid.raidId, 'mine')}
                        className={`mb-2.5 cursor-pointer rounded-[24px] border p-4 backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98] ${
                          raid.status === 'ACTIVE'
                            ? 'border-white/50 bg-white/64 shadow-[0_20px_42px_rgba(245,158,11,0.12)]'
                            : 'border-white/45 bg-white/56 shadow-[0_18px_40px_rgba(15,23,42,0.08)]'
                        }`}
                      >
                        <div className="mb-1.5 flex items-center gap-2">
                          <span
                            className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${getRaidStatusBadge(raid, now).className}`}
                          >
                            {getRaidStatusBadge(raid, now).label}
                          </span>
                          <span className={`ml-auto text-[10px] font-extrabold ${participationStatus === 'HOST' ? 'text-primary-600' : 'text-emerald-600'}`}>
                            {participationStatus === 'HOST' ? '주최자' : '신청 완료'}
                          </span>
                        </div>
                        <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                        <p className="text-[11px] font-semibold text-slate-500">
                          <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                          {raid.raidType === 'OFFICIAL' ? '터틀 플로깅' : '에코 플로깅'}
                        </p>
                        {raid.status === 'ACTIVE' && participationStatus !== 'HOST' && (
                          <div className="mt-2.5 rounded-2xl bg-amber-50/90 px-3 py-2 text-[11px] font-bold text-amber-700">
                            현장에서 QR을 찍으면 참여가 인증돼요.
                          </div>
                        )}
                        {raid.status === 'ACTIVE' && participationStatus === 'HOST' && (
                          <div className="mt-2.5 rounded-2xl bg-primary-50/80 px-3 py-2 text-[11px] font-bold text-primary-600">
                            상세 페이지에서 참여자용 QR을 보여줄 수 있어요.
                          </div>
                        )}
                        {raid.status === 'SCHEDULED' && participationStatus === 'APPLIED' && canCancelBeforeStart(raid, now) && (
                          <div className="mt-2.5 flex justify-end" onClick={(e) => e.stopPropagation()}>
                            <button
                              onClick={() => handleCancelRequest(raid)}
                              className="rounded-xl bg-red-50 px-3.5 py-2 text-[11px] font-bold text-red-600"
                            >
                              신청 취소
                            </button>
                          </div>
                        )}
                        {raid.status === 'SCHEDULED' && participationStatus === 'APPLIED' && !canCancelBeforeStart(raid, now) && (
                          <div className="mt-2.5 rounded-2xl bg-slate-100 px-3 py-2 text-[11px] font-bold text-slate-500">
                            참여 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.
                          </div>
                        )}
                        {participationStatus === 'HOST' && raid.status === 'SCHEDULED' && (
                          <div className="mt-2 rounded-2xl bg-primary-50/80 px-3 py-2 text-[11px] font-bold text-primary-600">
                            {canCancelBeforeStart(raid, now)
                              ? `내가 만든 플로깅입니다. 시작 ${CANCEL_CUTOFF_HOURS}시간 전까지 취소할 수 있어요.`
                              : `내가 만든 플로깅입니다. 시작 ${HOST_START_WINDOW_MINUTES}분 전부터 시작할 수 있어요.`}
                          </div>
                        )}
                      </motion.div>
                      ))}

                      {delayedMyRaids.map(({ raid, participationStatus }, i) => (
                        <motion.div
                          key={raid.raidId}
                          variants={fadeIn}
                          initial="hidden"
                          animate="visible"
                          custom={activeMyRaids.length + i}
                          onClick={() => openRaidDetail(raid.raidId, 'mine')}
                          className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                        >
                          <div className="mb-1.5 flex items-center gap-2">
                            <span className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${getRaidStatusBadge(raid, now).className}`}>
                              {getRaidStatusBadge(raid, now).label}
                            </span>
                            <span className={`ml-auto text-[10px] font-extrabold ${participationStatus === 'HOST' ? 'text-primary-600' : 'text-emerald-600'}`}>
                              {participationStatus === 'HOST' ? '주최자' : '신청 완료'}
                            </span>
                          </div>
                          <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                          <p className="text-[11px] font-semibold text-slate-500">
                            <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                            {raid.raidType === 'OFFICIAL' ? '터틀 플로깅' : '에코 플로깅'}
                          </p>
                        </motion.div>
                      ))}

                      {scheduledMyRaids.map(({ raid, participationStatus }, i) => (
                        <motion.div
                          key={raid.raidId}
                          variants={fadeIn}
                          initial="hidden"
                          animate="visible"
                          custom={activeMyRaids.length + delayedMyRaids.length + i}
                          onClick={() => openRaidDetail(raid.raidId, 'mine')}
                          className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                        >
                          <div className="mb-1.5 flex items-center gap-2">
                            <span className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${getRaidStatusBadge(raid, now).className}`}>
                              {getRaidStatusBadge(raid, now).label}
                            </span>
                            <span className={`ml-auto text-[10px] font-extrabold ${participationStatus === 'HOST' ? 'text-primary-600' : 'text-emerald-600'}`}>
                              {participationStatus === 'HOST' ? '주최자' : '신청 완료'}
                            </span>
                          </div>
                          <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                          <p className="text-[11px] font-semibold text-slate-500">
                            <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                            {raid.raidType === 'OFFICIAL' ? '터틀 플로깅' : '에코 플로깅'}
                          </p>
                          {participationStatus === 'APPLIED' && canCancelBeforeStart(raid, now) && (
                            <div className="mt-2.5 flex justify-end" onClick={(e) => e.stopPropagation()}>
                              <button
                                onClick={() => handleCancelRequest(raid)}
                                className="rounded-xl bg-red-50 px-3.5 py-2 text-[11px] font-bold text-red-600"
                              >
                                신청 취소
                              </button>
                            </div>
                          )}
                          {participationStatus === 'APPLIED' && !canCancelBeforeStart(raid, now) && (
                            <div className="mt-2.5 rounded-2xl bg-slate-100 px-3 py-2 text-[11px] font-bold text-slate-500">
                              참여 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.
                            </div>
                          )}
                          {participationStatus === 'HOST' && (
                            <div className="mt-2 rounded-2xl bg-primary-50/80 px-3 py-2 text-[11px] font-bold text-primary-600">
                              {canCancelBeforeStart(raid, now)
                                ? `내가 만든 플로깅입니다. 시작 ${CANCEL_CUTOFF_HOURS}시간 전까지 취소할 수 있어요.`
                                : `내가 만든 플로깅입니다. 시작 ${HOST_START_WINDOW_MINUTES}분 전부터 시작할 수 있어요.`}
                            </div>
                          )}
                        </motion.div>
                      ))}
                    </>
                  ) : (
                    <EmptyState imageSrc="/not_scheduled.png" />
                  )}
                </section>

                <section className="mt-6 rounded-[24px] border border-white/55 bg-white/58 px-3 py-3 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="text-[15px] font-extrabold tracking-[-0.02em] text-slate-950">
                      참여 완료
                    </h3>
                    <button
                      type="button"
                      onClick={() => navigate(`${ROUTES.RECORD_LIST}?tab=user&mine=1&returnTo=raidMine`)}
                      className="text-[11px] font-extrabold text-emerald-700"
                    >
                      전체 보기 -&gt;
                    </button>
                  </div>
                  {completedMyRaids.length > 0 ? (
                    completedMyRaids.slice(0, 3).map(({ raid, earnedPoints, rewardDescription, participationStatus }, i) => (
                      <motion.div
                        key={raid.raidId}
                        variants={fadeIn}
                        initial="hidden"
                        animate="visible"
                        custom={i}
                        onClick={() => navigate(buildCompletedRecordRoute(raid), { state: { from: MY_RAID_ROUTE } })}
                        className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 opacity-90 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                      >
                        <div className="mb-1.5 flex items-center gap-2">
                          <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700">
                            완료
                          </span>
                          <span className="ml-auto text-[9px] font-semibold text-slate-400">
                            {formatDate(raid.scheduledAt)} · {raid.raidType === 'OFFICIAL' ? '터틀 플로깅' : '에코 플로깅'}
                          </span>
                        </div>
                        <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                        <p className="text-[11px] font-semibold text-slate-500">
                          <MapPin size={12} className="inline -mt-0.5" /> {raid.location}
                        </p>
                        <div className="mt-2.5 flex items-center justify-between">
                          <span className={`text-[13px] font-extrabold ${earnedPoints && earnedPoints > 0 ? 'text-emerald-600' : 'text-slate-500'}`}>
                            {formatEarnedPoints(earnedPoints) ?? (participationStatus === 'HOST' ? '주최 완료' : '경험치 없음')}
                          </span>
                          <span className="text-[11px] font-semibold text-slate-400">
                            {rewardDescription ?? '기록 보기'} →
                          </span>
                        </div>
                      </motion.div>
                    ))
                  ) : (
                    <EmptyState imageSrc="/not_completed.png" />
                  )}
                </section>
              </div>
            </motion.div>
          )}
        </AnimatePresence>
      </div>

      <ApplyToast show={showApplyToast} />
      <CancelToast show={showCancelToast} />

      <CancelConfirmModal
        open={!!cancelTarget}
        title={cancelTarget?.title ?? ''}
        isPending={cancelApplyMutation.isPending}
        onCancel={() => {
          if (cancelApplyMutation.isPending) return
          setCancelTarget(null)
        }}
        onConfirm={handleCancelConfirm}
      />

      <CleanupPolicySheet open={showPolicySheet} onClose={() => setShowPolicySheet(false)} />
      <LoginPromptSheet
        isOpen={showCreateLoginPrompt}
        onClose={() => setShowCreateLoginPrompt(false)}
        context="create"
      />

      <QrScannerSheet
        open={!!scanTarget}
        raidId={scanTarget?.raidId ?? ''}
        onClose={() => setScanTarget(null)}
        onSuccess={handleVerifySuccess}
      />

      <QrCertModal
        open={!!verifyResult}
        result={verifyResult}
        isLoggedIn={isLoggedIn}
        onClose={() => setVerifyResult(null)}
      />
    </div>
  )
}
