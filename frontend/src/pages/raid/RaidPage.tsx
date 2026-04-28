import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Plus, MapPin, Check } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { participationApi } from '@/api/participation'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import type { Raid, PagedResponse, VerifyResponse, RaidType } from '@/types'
import type { ParticipationHistoryItem } from '@/types/participation'
import backgroundPng from '@/assets/background.png'
import turtleDefaultImage from '@/assets/turtle_default.png'

function dDay(d: string) {
  const diff = Math.ceil((new Date(d).getTime() - Date.now()) / 86400000)
  if (diff <= 0) return '오늘'
  return `D-${diff}`
}

function formatTime(d: string) {
  return new Date(d).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', hour12: false })
}

function formatDate(d: string) {
  const date = new Date(d)
  return `${(date.getMonth() + 1).toString().padStart(2, '0')}.${date.getDate().toString().padStart(2, '0')}`
}

function buildFallbackRaid(item: ParticipationHistoryItem): Raid {
  return {
    raidId: item.raidId,
    raidType: item.raid.type as RaidType,
    title: item.raid.title,
    description: item.description ?? '',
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
  }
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
  onDetail,
  onApply,
  onQR,
}: {
  raid: Raid
  type: RaidType
  onDetail: () => void
  onApply: () => void
  onQR: () => void
}) {
  const isActive = raid.status === 'ACTIVE'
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
          {isActive ? '진행 중' : `예정 · ${dDay(raid.scheduledAt)}`}
        </span>
        {type === 'CITIZEN' && raid.hostNickname && (
          <span className="ml-auto text-[10px] font-semibold text-slate-400">by {raid.hostNickname}</span>
        )}
      </div>

      <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
      <p className="mb-3 text-[11px] font-semibold text-slate-500">
        <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
        {isActive && raid.startedAt ? `오늘 ${formatTime(raid.startedAt)}` : formatDate(raid.scheduledAt)}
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
            QR 인증
          </button>
        ) : (
          <button
            onClick={onApply}
            className="flex-1 rounded-2xl border border-white/45 bg-white/75 py-2.5 text-[12px] font-bold text-slate-600"
          >
            참여 신청하기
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
  const userRole = useAuthStore((s) => s.user?.role)
  const isAdmin = userRole === 'ADMIN' || userRole === 'SUPER_ADMIN' || userRole === 'RAID_MANAGER'
  const [tab, setTab] = useState<'official' | 'user' | 'mine'>('official')
  const [mineTypeFilter, setMineTypeFilter] = useState<{ OFFICIAL: boolean; CITIZEN: boolean }>({
    OFFICIAL: true,
    CITIZEN: true,
  })
  const [showApplyToast, setShowApplyToast] = useState(false)
  const [showCancelToast, setShowCancelToast] = useState(false)
  const [scanTarget, setScanTarget] = useState<{ raidId: string; raidType: RaidType } | null>(null)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [cancelTarget, setCancelTarget] = useState<{ raidId: string; raidType: RaidType; title: string } | null>(null)

  // 리스트 컨텍스트라 여러 raidId 를 다루므로 useRaidParticipation 훅을 적용하지 않고
  // participationApi 를 직접 호출. 캐시 동기화는 onSuccess 에서 setQueryData 로 수행.
  const applyMutation = useMutation({
    mutationFn: ({ raidId }: { raidId: string; raidType: RaidType }) =>
      participationApi.apply(raidId).then((r) => r.data),
    onSuccess: (data, variables) => {
      queryClient.setQueryData(['participation', String(variables.raidId)], data)
      setShowApplyToast(true)
      setTimeout(() => setShowApplyToast(false), 2500)
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      setTab('mine')
    },
  })

  // BE 가 raidId 기반 cancel 을 제공하지 않으므로 history 조회 후 participationId 로 cancel.
  // 향후 GET /raids/{id}/participations/me 도입 시 단일 호출로 정리 가능.
  const cancelApplyMutation = useMutation({
    mutationFn: async ({ raidId }: { raidId: string; raidType: RaidType }) => {
      const { data } = await participationApi.getMyHistory({ size: 100 })
      const target = data.items.find(
        (p) => String(p.raidId) === String(raidId) && p.status === 'APPLIED',
      )
      if (!target) throw new Error('no active participation')
      await participationApi.cancel(target.id)
      return { raidId, participationId: target.id }
    },
    onSuccess: (result) => {
      queryClient.removeQueries({ queryKey: ['participation', String(result.raidId)] })
      setCancelTarget(null)
      setShowCancelToast(true)
      setTimeout(() => setShowCancelToast(false), 2500)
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

  function handleQR(raidId: string, raidType: RaidType) {
    setScanTarget({ raidId, raidType })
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
  const createdRaids = createdData?.items ?? []

  type MyRaidItem = { raid: Raid; participationStatus: 'APPLIED' | 'VERIFIED' | 'CANCELLED' | 'COMPLETED' | 'HOST' }

  const participatedItems: MyRaidItem[] = myParticipations.map((item) => ({
    raid: raidLookup.get(item.raidId) ?? buildFallbackRaid(item),
    participationStatus: item.status,
  }))
  const createdItems: MyRaidItem[] = createdRaids
    .filter((r) => !myParticipations.some((p) => p.raidId === r.raidId))
    .map((raid) => ({ raid, participationStatus: 'HOST' as const }))
  const allMyItems: MyRaidItem[] = [...participatedItems, ...createdItems]

  const upcomingMyRaids = allMyItems
    .filter(({ raid }) => mineTypeFilter[raid.raidType])
    .filter(({ raid, participationStatus }) => raid.status !== 'COMPLETED' && participationStatus !== 'CANCELLED')
  const completedMyRaids = allMyItems
    .filter(({ raid }) => mineTypeFilter[raid.raidType])
    .filter(({ raid, participationStatus }) => raid.status === 'COMPLETED' || participationStatus === 'COMPLETED')

  const activeOfficial = officialRaids.filter((r) => r.status === 'ACTIVE')
  const scheduledOfficial = officialRaids.filter((r) => r.status === 'SCHEDULED')
  const endedOfficial = officialRaids.filter((r) => r.status === 'COMPLETED')
  const activeUser = userRaids.filter((r) => r.status === 'ACTIVE')
  const scheduledUser = userRaids.filter((r) => r.status === 'SCHEDULED')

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
                <p className="text-[26px] font-black leading-[1.2] tracking-[-0.03em] text-slate-900">
                  함께 참여하는
                  <br />
                  오늘의 클린업
                </p>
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
            <motion.div
              key="official"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="px-4 py-4 space-y-3"
            >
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
              {[...activeOfficial, ...scheduledOfficial].map((raid, i) => (
                <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                  <RaidCard
                    raid={raid}
                    type="OFFICIAL"
                    onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))}
                    onApply={() => handleApply(raid.raidId, 'OFFICIAL')}
                    onQR={() => handleQR(raid.raidId, 'OFFICIAL')}
                  />
                </motion.div>
              ))}

              {endedOfficial.length > 0 && (
                <section className="mt-4 rounded-[28px] border border-white/40 bg-white/52 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
                  <h3 className="mb-3 text-[13px] font-extrabold text-slate-900">지난 클린업</h3>
                  <div className="space-y-2">
                    {endedOfficial.slice(0, 3).map((raid, i) => (
                      <div
                        key={raid.raidId}
                        className={`flex items-center gap-3 rounded-2xl px-1 py-2 ${i > 0 ? 'border-t border-white/45' : ''}`}
                      >
                        <div className={`h-2.5 w-2.5 rounded-full ${i < 2 ? 'bg-emerald-500' : 'bg-sky-300'}`} />
                        <span className="flex-1 text-[12px] font-semibold text-slate-600">{raid.title}</span>
                        <span className="text-[11px] font-bold text-emerald-600">+120점</span>
                      </div>
                    ))}
                  </div>
                </section>
              )}

              {activeOfficial.length === 0 && scheduledOfficial.length === 0 && (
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

              <div className="px-4 py-4 space-y-3">
                {activeUser.length > 0 && (
                  <>
                    <h3 className="px-1 text-[13px] font-extrabold text-slate-900">진행 중</h3>
                    {activeUser.map((r, i) => (
                      <motion.div key={r.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard
                          raid={r}
                          type="CITIZEN"
                          onDetail={() => navigate(buildRoute.raidDetail(r.raidId))}
                          onApply={() => handleApply(r.raidId, 'CITIZEN')}
                          onQR={() => handleQR(r.raidId, 'CITIZEN')}
                        />
                      </motion.div>
                    ))}
                  </>
                )}

                {scheduledUser.length > 0 && (
                  <>
                    <h3 className="mt-2 px-1 text-[13px] font-extrabold text-slate-900">예정된 여러분 클린업</h3>
                    {scheduledUser.map((r, i) => (
                      <motion.div key={r.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard
                          raid={r}
                          type="CITIZEN"
                          onDetail={() => navigate(buildRoute.raidDetail(r.raidId))}
                          onApply={() => handleApply(r.raidId, 'CITIZEN')}
                          onQR={() => handleQR(r.raidId, 'CITIZEN')}
                        />
                      </motion.div>
                    ))}
                  </>
                )}

                {activeUser.length === 0 && scheduledUser.length === 0 && (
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
                      참여 예정
                    </h3>
                    <span className="rounded-full bg-amber-100/80 px-2.5 py-1 text-[10px] font-bold text-amber-700">
                      {upcomingMyRaids.length}개
                    </span>
                  </div>
                  {upcomingMyRaids.length > 0 ? (
                    upcomingMyRaids.map(({ raid, participationStatus }, i) => (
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
                            {raid.status === 'ACTIVE' ? '오늘 진행 중' : `예정 · ${dDay(raid.scheduledAt)}`}
                          </span>
                          {participationStatus === 'HOST'
                            ? <span className="ml-auto text-[9px] font-bold text-primary-600">👑 주최자</span>
                            : <span className="ml-auto text-[9px] font-bold text-emerald-600">✓ 신청완료</span>
                          }
                        </div>
                        <p className="mb-1 text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                        <p className="text-[11px] font-semibold text-slate-500">
                          <MapPin size={12} className="inline -mt-0.5" /> {raid.location} ·{' '}
                          {raid.raidType === 'OFFICIAL' ? '거북이' : '여러분'}
                        </p>
                        {raid.status === 'ACTIVE' && (
                          <div className="mt-2.5 rounded-2xl bg-amber-50/90 px-3 py-2 text-[11px] font-bold text-amber-700">
                            현장에서 QR을 찍어야 인증 완료돼요 📷
                          </div>
                        )}
                        {raid.status === 'SCHEDULED' && participationStatus === 'APPLIED' && (
                          <div className="mt-2.5 flex justify-end" onClick={(e) => e.stopPropagation()}>
                            <button
                              onClick={() => handleCancelRequest(raid)}
                              className="rounded-xl bg-red-50 px-3.5 py-2 text-[11px] font-bold text-red-600"
                            >
                              신청 취소
                            </button>
                          </div>
                        )}
                        {participationStatus === 'HOST' && raid.status === 'SCHEDULED' && (
                          <div className="mt-2 rounded-2xl bg-primary-50/80 px-3 py-2 text-[11px] font-bold text-primary-600">
                            내가 만든 클린업이에요 🐢
                          </div>
                        )}
                      </motion.div>
                    ))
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
                    completedMyRaids.map(({ raid }, i) => (
                      <motion.div
                        key={raid.raidId}
                        variants={fadeIn}
                        initial="hidden"
                        animate="visible"
                        custom={i}
                        onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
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
                          <span className="text-[13px] font-extrabold text-emerald-600">+120점 획득</span>
                          <span className="text-[11px] font-semibold text-slate-400">QR 인증 완료 · 기록 보기 →</span>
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
