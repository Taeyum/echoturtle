import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { Check, Info, MapPin, Plus } from 'lucide-react'
import { participationApi } from '@/api/participation'
import { userApi } from '@/api/user'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import BottomSheet from '@/components/common/BottomSheet'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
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
          className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${
            isActive ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'
          }`}
        >
          {isActive ? '진행 중' : isDelayed ? '지연됨' : `예정 · ${dDay(raid.scheduledAt)}`}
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
    <BottomSheet isOpen={open} onClose={onClose} title="클린업 정책 안내">
      <div className="space-y-4 px-5 py-5 text-[13px] leading-relaxed text-slate-600">
        <section className="rounded-2xl bg-slate-50 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">상태 기준</p>
          <p className="mt-2">클린업은 시작 전까지 예정으로 표시되고, 주최자가 직접 시작해야 진행 중으로 바뀌어요.</p>
          <p className="mt-1">시작 시각이 지났는데 아직 시작하지 않은 클린업은 지연됨으로 표시돼요.</p>
          <p className="mt-1">종료 시각이 지난 클린업도 리스트에서 자동으로 제외돼요.</p>
        </section>

        <section className="rounded-2xl bg-emerald-50/70 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">주최자 기준</p>
          <p className="mt-2">클린업 시작 버튼은 시작 {HOST_START_WINDOW_MINUTES}분 전부터 보여요.</p>
          <p className="mt-1">클린업 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.</p>
          <p className="mt-1">클린업을 시작하면 참여 인증용 QR이 생성되고, 종료하면 QR은 자동으로 사라져요.</p>
        </section>

        <section className="rounded-2xl bg-sky-50/70 px-4 py-4">
          <p className="text-[14px] font-extrabold text-slate-900">참여자 기준</p>
          <p className="mt-2">참여 신청 취소는 시작 {CANCEL_CUTOFF_HOURS}시간 전까지만 가능해요.</p>
          <p className="mt-1">진행 중에는 주최자가 보여주는 현재 QR로만 참여 인증할 수 있어요.</p>
          <p className="mt-1">QR이 재발급되면 이전 QR은 바로 무효가 돼요.</p>
        </section>
      </div>
    </BottomSheet>
  )
}

function EmptyState({
  emoji,
  title,
  description,
}: {
  emoji: string
  title: string
  description?: string
}) {
  return (
    <div className="rounded-[28px] border border-white/40 bg-white/50 px-5 py-12 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
      <span className="mb-3 block text-4xl">{emoji}</span>
      <p className="text-[14px] font-bold text-slate-500">{title}</p>
      {description && <p className="mt-1 text-[12px] font-medium text-slate-400">{description}</p>}
    </div>
  )
}

export default function RaidPage() {
  const navigate = useNavigate()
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

  const [tab, setTab] = useState<'official' | 'user' | 'mine'>('official')
  const [mineTypeFilter, setMineTypeFilter] = useState<{ OFFICIAL: boolean; CITIZEN: boolean }>({
    OFFICIAL: true,
    CITIZEN: true,
  })
  const [showApplyToast, setShowApplyToast] = useState(false)
  const [showCancelToast, setShowCancelToast] = useState(false)
  const [showPolicySheet, setShowPolicySheet] = useState(false)
  const [scanTarget, setScanTarget] = useState<{ raidId: string; raidType: RaidType } | null>(null)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [cancelTarget, setCancelTarget] = useState<{ raidId: string; raidType: RaidType; title: string } | null>(null)
  const now = useLiveNow(30_000)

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
      setTab('mine')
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
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
  }

  const { data: officialData } = useQuery<PagedResponse<Raid>>({
    queryKey: ['raids', 'all'],
    queryFn: () => raidApi.getOfficialRaids({ page: 0, size: 50 }),
  })
  const { data: userData } = useQuery<PagedResponse<Raid>>({
    queryKey: ['user-raids', 'all'],
    queryFn: () => raidApi.getCitizenRaids({ page: 0, size: 50 }),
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
  const userRaids = userData?.items ?? []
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
  const endedOfficial = officialRaids.filter((r) => r.status === 'COMPLETED')
  const activeUser = visibleUserRaids.filter((r) => r.status === 'ACTIVE')
  const delayedUser = visibleUserRaids.filter((r) => r.status === 'SCHEDULED' && isRaidDelayed(r, now))
  const scheduledUser = visibleUserRaids.filter((r) => r.status === 'SCHEDULED' && !isRaidDelayed(r, now))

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

      <div className="relative z-10 flex-1 overflow-y-auto pb-24">
        <section className="px-4 pt-5">
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, ease: 'easeOut' }}
            className="relative overflow-hidden rounded-[30px] border border-white/45 bg-white/58 p-5 shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl"
          >
            <div className="absolute inset-0 bg-[linear-gradient(135deg,rgba(255,255,255,0.24),rgba(110,231,183,0.08),rgba(125,211,252,0.16))]" />
            <div className="relative flex items-center gap-4">
              <div className="min-w-0 flex-1">
                <div className="flex items-start gap-2">
                  <p className="text-[26px] font-black leading-[1.2] tracking-[-0.03em] text-slate-900">
                    함께 참여하는
                    <br />
                    오늘의 클린업
                  </p>
                  <button
                    type="button"
                    onClick={() => setShowPolicySheet(true)}
                    className="mt-1 inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full border border-white/60 bg-white/70 text-slate-500 shadow-[0_8px_18px_rgba(15,23,42,0.08)] transition hover:text-slate-700"
                    aria-label="클린업 정책 안내 열기"
                  >
                    <Info size={14} />
                  </button>
                </div>
                <p className="mt-2 text-[13px] font-medium leading-relaxed text-slate-500">
                  거북이 클린업과 시민 클린업 일정을 확인하고 바로 참여할 수 있어요.
                </p>
              </div>
              <div className="relative flex h-[112px] w-[112px] shrink-0 items-center justify-center">
                <div className="absolute inset-0 rounded-full bg-white/55 blur-2xl" />
                <img src={turtleDefaultImage} alt="" className="relative h-[98px] w-[98px] object-contain drop-shadow-[0_18px_28px_rgba(15,118,110,0.18)]" />
              </div>
            </div>
          </motion.div>
        </section>

        <div className="px-4 pt-4">
          <div className="grid grid-cols-3 gap-2 rounded-[24px] border border-white/40 bg-white/50 p-1.5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            {[
              { key: 'official' as const, label: '거북이' },
              { key: 'user' as const, label: '여러분' },
              { key: 'mine' as const, label: '내 클린업' },
            ].map((t) => (
              <button
                key={t.key}
                onClick={() => {
                  if (t.key === 'mine' && !isLoggedIn) {
                    navigate(ROUTES.LOGIN)
                    return
                  }
                  setTab(t.key)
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
                  거북이 클린업 만들기
                </motion.button>
              )}

              {activeOfficial.length > 0 && (
                <section className="space-y-3">
                  <h3 className="px-1 text-[13px] font-extrabold text-slate-900">진행 중</h3>
                  {activeOfficial.map((raid, i) => (
                    <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                      <RaidCard
                        raid={raid}
                        type="OFFICIAL"
                        isHost={raid.hostUserId === currentUserId}
                        isApplied={appliedRaidIds.has(raid.raidId)}
                        onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                        onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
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
                          onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                          onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        />
                      </motion.div>
                    ))}
                  </div>
                </section>
              )}

              {scheduledOfficial.length > 0 && (
                <section className="rounded-[24px] border border-white/40 bg-white/45 px-3 py-3">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="inline-flex items-center rounded-full border border-slate-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-slate-700 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
                      예정된 클린업
                    </h3>
                    <span className="rounded-full bg-slate-100/90 px-2.5 py-1 text-[10px] font-bold text-slate-600">
                      {scheduledOfficial.length}개
                    </span>
                  </div>
                  <div className="space-y-3">
                    {scheduledOfficial.map((raid, i) => (
                      <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard
                          raid={raid}
                          type="OFFICIAL"
                          isHost={raid.hostUserId === currentUserId}
                          isApplied={appliedRaidIds.has(raid.raidId)}
                          onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                          onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        />
                      </motion.div>
                    ))}
                  </div>
                </section>
              )}

              {endedOfficial.length > 0 && (
                <section className="mt-4 rounded-[28px] border border-white/40 bg-white/52 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
                  <h3 className="mb-3 text-[13px] font-extrabold text-slate-900">지난 클린업</h3>
                  <div className="space-y-2">
                    {endedOfficial.slice(0, 3).map((raid, i) => (
                      <button
                        key={raid.raidId}
                        type="button"
                        onClick={() => navigate(buildCompletedRecordRoute(raid))}
                        className={`flex w-full items-center gap-3 rounded-2xl px-1 py-2 text-left ${i > 0 ? 'border-t border-white/45' : ''}`}
                      >
                        <div className={`h-2.5 w-2.5 rounded-full ${i < 2 ? 'bg-emerald-500' : 'bg-sky-300'}`} />
                        <span className="flex-1 text-[12px] font-semibold text-slate-600">{raid.title}</span>
                        <span className="text-[11px] font-bold text-slate-400">기록 보기 →</span>
                      </button>
                    ))}
                  </div>
                </section>
              )}

              {activeOfficial.length === 0 && delayedOfficial.length === 0 && scheduledOfficial.length === 0 && (
                <EmptyState emoji="🐢" title="예정된 클린업이 없어요" />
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
                      navigate(ROUTES.LOGIN)
                      return
                    }
                    navigate(ROUTES.RAID_CREATE)
                  }}
                  className="w-full rounded-[22px] bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3.5 text-[13px] font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]"
                >
                  <Plus size={18} className="mr-1 inline -mt-0.5" />
                  클린업 만들기
                </motion.button>
              </div>

              <div className="space-y-3 px-4 py-4">
                {activeUser.length > 0 && (
                  <>
                    <h3 className="px-1 text-[13px] font-extrabold text-slate-900">진행 중</h3>
                    {activeUser.map((raid, i) => (
                      <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard
                          raid={raid}
                          type="CITIZEN"
                          isHost={raid.hostUserId === currentUserId}
                          isApplied={appliedRaidIds.has(raid.raidId)}
                          onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          onApply={() => handleApply(raid.raidId, 'CITIZEN')}
                          onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        />
                      </motion.div>
                    ))}
                  </>
                )}

                {delayedUser.length > 0 && (
                  <>
                    <h3 className="mt-2 px-1 text-[13px] font-extrabold text-amber-700">지연됨</h3>
                    {delayedUser.map((raid, i) => (
                      <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={activeUser.length + i}>
                        <RaidCard
                          raid={raid}
                          type="CITIZEN"
                          isHost={raid.hostUserId === currentUserId}
                          isApplied={appliedRaidIds.has(raid.raidId)}
                          onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          onApply={() => handleApply(raid.raidId, 'CITIZEN')}
                          onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        />
                      </motion.div>
                    ))}
                  </>
                )}

                {scheduledUser.length > 0 && (
                  <>
                    <h3 className="mt-2 px-1 text-[13px] font-extrabold text-slate-900">예정된 여러분 클린업</h3>
                    {scheduledUser.map((raid, i) => (
                      <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard
                          raid={raid}
                          type="CITIZEN"
                          isHost={raid.hostUserId === currentUserId}
                          isApplied={appliedRaidIds.has(raid.raidId)}
                          onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          onApply={() => handleApply(raid.raidId, 'CITIZEN')}
                          onQR={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        />
                      </motion.div>
                    ))}
                  </>
                )}

                {activeUser.length === 0 && delayedUser.length === 0 && scheduledUser.length === 0 && (
                  <EmptyState emoji="🤝" title="여러분 클린업이 없어요" description="직접 만들어서 함께 참여를 열어보세요." />
                )}
              </div>
            </motion.div>
          )}

          {tab === 'mine' && (
            <motion.div key="mine" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
              <div className="px-4 py-4">
                <div className="mb-4 flex gap-2">
                  {[
                    { key: 'OFFICIAL' as const, label: '거북이' },
                    { key: 'CITIZEN' as const, label: '여러분' },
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
                          className={`flex h-4.5 w-4.5 items-center justify-center rounded-[5px] border text-[10px] ${
                            checked
                              ? 'border-emerald-400 bg-emerald-500 text-white'
                              : 'border-slate-300 bg-white/70 text-transparent'
                          }`}
                        >
                          ✓
                        </span>
                        {item.label}
                      </button>
                    )
                  })}
                </div>

                <section className="rounded-[24px] border border-amber-100/45 bg-amber-50/18 px-3 py-3">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="inline-flex items-center rounded-full border border-amber-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-amber-700 shadow-[0_8px_18px_rgba(245,158,11,0.08)]">
                      참여 중 / 예정
                    </h3>
                    <span className="rounded-full bg-amber-100/80 px-2.5 py-1 text-[10px] font-bold text-amber-700">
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
                        onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                        className={`mb-2.5 cursor-pointer rounded-[24px] border p-4 backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98] ${
                          raid.status === 'ACTIVE'
                            ? 'border-white/50 bg-white/64 shadow-[0_20px_42px_rgba(245,158,11,0.12)]'
                            : 'border-white/45 bg-white/56 shadow-[0_18px_40px_rgba(15,23,42,0.08)]'
                        }`}
                      >
                        <div className="mb-1.5 flex items-center gap-2">
                          <span
                            className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${
                              raid.status === 'ACTIVE' ? 'bg-amber-50 text-amber-700' : 'bg-slate-100 text-slate-500'
                            }`}
                          >
                            {raid.status === 'ACTIVE'
                              ? '오늘 진행 중'
                              : isRaidDelayed(raid, now)
                                ? '지연됨'
                                : `예정 · 시작까지 ${getStartCountdownLabel(raid.scheduledAt, now)}`}
                          </span>
                          {participationStatus === 'HOST' ? (
                            <span className="ml-auto text-[9px] font-bold text-primary-600">👑 주최자</span>
                          ) : (
                            <span className="ml-auto text-[9px] font-bold text-emerald-600">✓ 신청완료</span>
                          )}
                        </div>
                        <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                        <p className="text-[11px] font-semibold text-slate-500">
                          <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                          {raid.raidType === 'OFFICIAL' ? '거북이' : '여러분'}
                        </p>
                        {raid.status === 'ACTIVE' && participationStatus !== 'HOST' && (
                          <div className="mt-2.5 rounded-2xl bg-amber-50/90 px-3 py-2 text-[11px] font-bold text-amber-700">
                            현장에서 QR을 찍어야 인증 완료돼요 📷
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
                              ? `내가 만든 클린업이에요. 시작 ${CANCEL_CUTOFF_HOURS}시간 전까지 취소할 수 있어요.`
                              : `내가 만든 클린업이에요. 이제 취소할 수 없고, 시작 ${HOST_START_WINDOW_MINUTES}분 전부터 시작할 수 있어요.`}
                          </div>
                        )}
                      </motion.div>
                      ))}

                      {delayedMyRaids.length > 0 && (
                        <div className="mb-2 px-1 pt-1 text-[12px] font-extrabold text-amber-700">지연됨</div>
                      )}
                      {delayedMyRaids.map(({ raid, participationStatus }, i) => (
                        <motion.div
                          key={raid.raidId}
                          variants={fadeIn}
                          initial="hidden"
                          animate="visible"
                          custom={activeMyRaids.length + i}
                          onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                        >
                          <div className="mb-1.5 flex items-center gap-2">
                            <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[10px] font-bold text-slate-500">지연됨</span>
                            {participationStatus === 'HOST' ? (
                              <span className="ml-auto text-[9px] font-bold text-primary-600">👑 주최자</span>
                            ) : (
                              <span className="ml-auto text-[9px] font-bold text-emerald-600">✓ 신청완료</span>
                            )}
                          </div>
                          <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                          <p className="text-[11px] font-semibold text-slate-500">
                            <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                            {raid.raidType === 'OFFICIAL' ? '거북이' : '여러분'}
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
                          onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                          className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                        >
                          <div className="mb-1.5 flex items-center gap-2">
                            <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[10px] font-bold text-slate-500">
                              예정 · 시작까지 {getStartCountdownLabel(raid.scheduledAt, now)}
                            </span>
                            {participationStatus === 'HOST' ? (
                              <span className="ml-auto text-[9px] font-bold text-primary-600">👑 주최자</span>
                            ) : (
                              <span className="ml-auto text-[9px] font-bold text-emerald-600">✓ 신청완료</span>
                            )}
                          </div>
                          <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                          <p className="text-[11px] font-semibold text-slate-500">
                            <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                            {raid.raidType === 'OFFICIAL' ? '거북이' : '여러분'}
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
                                ? `내가 만든 클린업이에요. 시작 ${CANCEL_CUTOFF_HOURS}시간 전까지 취소할 수 있어요.`
                                : `내가 만든 클린업이에요. 이제 취소할 수 없고, 시작 ${HOST_START_WINDOW_MINUTES}분 전부터 시작할 수 있어요.`}
                            </div>
                          )}
                        </motion.div>
                      ))}
                    </>
                  ) : (
                    <EmptyState emoji="🗓️" title="예정된 클린업이 없어요" />
                  )}
                </section>

                <section className="mt-6 rounded-[24px] border border-emerald-100/45 bg-emerald-50/18 px-3 py-3">
                  <div className="mb-3 flex items-center justify-between px-1">
                    <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)]">
                      참여 완료
                    </h3>
                    <span className="rounded-full bg-emerald-100/80 px-2.5 py-1 text-[10px] font-bold text-emerald-700">
                      {completedMyRaids.length}개
                    </span>
                  </div>
                  {completedMyRaids.length > 0 ? (
                    completedMyRaids.map(({ raid, earnedPoints, rewardDescription, participationStatus }, i) => (
                      <motion.div
                        key={raid.raidId}
                        variants={fadeIn}
                        initial="hidden"
                        animate="visible"
                        custom={i}
                        onClick={() => navigate(buildCompletedRecordRoute(raid))}
                        className="mb-2.5 cursor-pointer rounded-[24px] border border-white/45 bg-white/56 p-4 opacity-90 shadow-[0_18px_40px_rgba(15,23,42,0.08)] backdrop-blur-lg transition-all last:mb-0 active:scale-[0.98]"
                      >
                        <div className="mb-1.5 flex items-center gap-2">
                          <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700">
                            완료 ✓
                          </span>
                          <span className="ml-auto text-[9px] font-semibold text-slate-400">
                            {formatDate(raid.scheduledAt)} · {raid.raidType === 'OFFICIAL' ? '거북이' : '여러분'}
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
                    <EmptyState emoji="🌊" title="완료된 클린업이 없어요" />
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
