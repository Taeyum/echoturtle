import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Plus, MapPin, Check } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES, buildRoute } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import type { Raid, PagedResponse, VerifyResponse } from '@/types'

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

const fadeIn = {
  hidden: { opacity: 0, y: 12 },
  visible: (i: number) => ({
    opacity: 1, y: 0,
    transition: { delay: i * 0.05, duration: 0.35 },
  }),
}

/* ─── Raid card ─── */
function RaidCard({ raid, type, onDetail, onApply, onQR }: { raid: Raid; type: 'official' | 'user'; onDetail: () => void; onApply: () => void; onQR: () => void }) {
  const isActive = raid.status === 'active'
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0

  return (
    <div
      onClick={onDetail}
      className={`bg-white rounded-2xl border p-4 cursor-pointer active:scale-[0.98] transition-all ${
        isActive ? 'border-primary-200 shadow-card' : 'border-gray-100'
      }`}
    >
      <div className="flex items-center gap-2 mb-2">
        <span className={`px-2.5 py-1 rounded-full text-[10px] font-bold ${
          isActive ? 'bg-primary-50 text-primary-700' : 'bg-gray-100 text-gray-500'
        }`}>
          {isActive ? '진행 중' : `예정 · ${dDay(raid.scheduledAt)}`}
        </span>
        {type === 'user' && raid.hostNickname && (
          <span className="text-[10px] font-semibold text-gray-400 ml-auto">by {raid.hostNickname}</span>
        )}
      </div>

      <p className="text-[14px] font-extrabold text-gray-900 mb-1">{raid.title}</p>
      <p className="text-[11px] font-semibold text-gray-400 mb-3">
        <MapPin size={12} className="inline -mt-0.5" /> {raid.location} · {isActive && raid.startedAt ? `오늘 ${formatTime(raid.startedAt)}` : formatDate(raid.scheduledAt)}
      </p>

      <div className="h-[6px] bg-gray-100 rounded-full overflow-hidden mb-1.5">
        <motion.div
          className={`h-full rounded-full ${isActive ? 'bg-primary-500' : 'bg-mint-300'}`}
          initial={{ width: 0 }}
          animate={{ width: `${progress}%` }}
          transition={{ duration: 0.8, ease: 'easeOut' }}
        />
      </div>
      <div className="flex justify-between text-[10px] font-semibold text-gray-400 mb-3">
        <span>참여자 {raid.participantCount}명</span>
        <span>목표 {raid.targetCount}명</span>
      </div>

      <div className="flex gap-2" onClick={(e) => e.stopPropagation()}>
        {isActive ? (
          <button onClick={onQR} className="flex-1 py-2.5 rounded-xl bg-primary-500 text-white text-[12px] font-bold">
            QR 인증
          </button>
        ) : (
          <button onClick={onApply} className="flex-1 py-2.5 rounded-xl bg-gray-100 text-gray-600 text-[12px] font-bold">
            참여 신청하기
          </button>
        )}
        <button onClick={onDetail} className="flex-1 py-2.5 rounded-xl border border-gray-200 text-gray-600 text-[12px] font-bold">
          상세 보기 →
        </button>
      </div>
    </div>
  )
}

/* ─── Apply success toast ─── */
function ApplyToast({ show }: { show: boolean }) {
  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 0, y: 30 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 30 }}
          className="absolute bottom-24 left-0 right-0 mx-auto w-fit z-50 bg-gray-800 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2"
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
          className="absolute bottom-24 left-0 right-0 mx-auto w-fit z-50 bg-gray-800 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2"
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
            className="fixed inset-0 bg-black/45 z-50"
            onClick={onCancel}
          />
          <motion.div
            initial={{ opacity: 0, y: 20, scale: 0.97 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 20, scale: 0.97 }}
            transition={{ type: 'spring', stiffness: 360, damping: 30 }}
            className="fixed left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 w-[86%] max-w-[340px] bg-white rounded-2xl p-5 z-50 shadow-float"
          >
            <p className="text-[15px] font-extrabold text-gray-900 text-center mb-2">신청을 취소할까요?</p>
            <p className="text-[12px] font-medium text-gray-400 text-center mb-5 leading-relaxed">
              {title}
              <br />
              참여 신청이 취소됩니다.
            </p>
            <div className="grid grid-cols-2 gap-2">
              <button
                onClick={onCancel}
                className="py-3 rounded-xl bg-gray-100 text-gray-600 text-[13px] font-bold"
                disabled={isPending}
              >
                닫기
              </button>
              <button
                onClick={onConfirm}
                className="py-3 rounded-xl bg-red-500 text-white text-[13px] font-bold disabled:opacity-60"
                disabled={isPending}
              >
                {isPending ? '취소 중...' : '신청 취소'}
              </button>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}


/* ─── Main ─── */
export default function RaidPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const [tab, setTab] = useState<'official' | 'user' | 'mine'>('official')
  const [mineFilter, setMineFilter] = useState<'all' | 'official' | 'user'>('all')
  const [showApplyToast, setShowApplyToast] = useState(false)
  const [showCancelToast, setShowCancelToast] = useState(false)
  const [scanTarget, setScanTarget] = useState<{ raidId: string; raidType: 'official' | 'user' } | null>(null)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [cancelTarget, setCancelTarget] = useState<{ raidId: string; raidType: 'official' | 'user'; title: string } | null>(null)

  // 참여 신청 mutation
  const applyMutation = useMutation({
    mutationFn: ({ raidId, raidType }: { raidId: string; raidType: 'official' | 'user' }) =>
      raidType === 'official'
        ? raidApi.apply(raidId)
        : raidApi.applyUserRaid(raidId),
    onSuccess: () => {
      setShowApplyToast(true)
      setTimeout(() => setShowApplyToast(false), 2500)
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
      setTab('mine')
    },
  })

  const cancelApplyMutation = useMutation({
    mutationFn: ({ raidId, raidType }: { raidId: string; raidType: 'official' | 'user' }) =>
      raidType === 'official'
        ? raidApi.cancelApply(raidId)
        : raidApi.cancelUserRaidApply(raidId),
    onSuccess: () => {
      setCancelTarget(null)
      setShowCancelToast(true)
      setTimeout(() => setShowCancelToast(false), 2500)
      queryClient.invalidateQueries({ queryKey: ['raids'] })
      queryClient.invalidateQueries({ queryKey: ['user-raids'] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
    },
  })

  function handleApply(raidId: string, raidType: 'official' | 'user') {
    if (!isLoggedIn) { navigate(ROUTES.LOGIN); return }
    applyMutation.mutate({ raidId, raidType })
  }

  function handleQR(raidId: string, raidType: 'official' | 'user') {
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
    queryClient.invalidateQueries({ queryKey: ['my-turtle'] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
  }

  const { data: officialData } = useQuery<PagedResponse<Raid>>({
    queryKey: ['raids', 'all'],
    queryFn: () => raidApi.getList({ page: 1, size: 50 }).then((r) => r.data),
  })
  const { data: userData } = useQuery<PagedResponse<Raid>>({
    queryKey: ['user-raids', 'all'],
    queryFn: () => raidApi.getUserRaidList({ page: 1, size: 50 }).then((r) => r.data),
  })
  const { data: myData } = useQuery({
    queryKey: ['me', 'raids', mineFilter],
    queryFn: () =>
      raidApi.getMyRaids({
        page: 1,
        type: mineFilter === 'all' ? undefined : mineFilter,
      }).then((r) => r.data),
    enabled: isLoggedIn,
  })

  const officialRaids = officialData?.items ?? []
  const userRaids = userData?.items ?? []
  const myRaids = myData?.items ?? []
  const filteredMyRaids = mineFilter === 'all'
    ? myRaids
    : myRaids.filter((raid) => raid.raidType === mineFilter)
  const upcomingMyRaids = filteredMyRaids.filter((raid) => raid.status !== 'ended')
  const completedMyRaids = filteredMyRaids.filter((raid) => raid.status === 'ended')

  const activeOfficial = officialRaids.filter((r) => r.status === 'active')
  const scheduledOfficial = officialRaids.filter((r) => r.status === 'scheduled')
  const endedOfficial = officialRaids.filter((r) => r.status === 'ended')
  const activeUser = userRaids.filter((r) => r.status === 'active')
  const scheduledUser = userRaids.filter((r) => r.status === 'scheduled')

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      <header className="flex items-center justify-between h-14 px-4 bg-white border-b border-gray-100">
        <h1 className="text-[16px] font-extrabold text-gray-900">클린업</h1>
        <span className="text-[11px] font-semibold text-gray-400">환경 지킴 캠페인</span>
      </header>

      {/* Tabs */}
      <div className="flex border-b border-gray-100 bg-white overflow-x-auto scrollbar-hide">
        {[
          { key: 'official' as const, label: '🐢 거북이' },
          { key: 'user' as const, label: '👥 시민' },
          { key: 'mine' as const, label: '🙋 내 클린업' },
        ].map((t) => (
          <button
            key={t.key}
            onClick={() => {
              if (t.key === 'mine' && !isLoggedIn) { navigate(ROUTES.LOGIN); return }
              setTab(t.key)
            }}
            className={`flex-1 min-w-[80px] text-center py-2.5 text-[12px] font-bold whitespace-nowrap border-b-[2.5px] transition-all ${
              tab === t.key ? 'text-primary-600 border-primary-500' : 'text-gray-400 border-transparent'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      <div className="flex-1 overflow-y-auto pb-24">
        <AnimatePresence mode="wait">
          {/* ─── 거북이 클린업 ─── */}
          {tab === 'official' && (
            <motion.div key="official" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} className="px-4 py-4 space-y-3">
              {[...activeOfficial, ...scheduledOfficial].map((raid, i) => (
                <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                  <RaidCard raid={raid} type="official" onDetail={() => navigate(buildRoute.raidDetail(raid.raidId))} onApply={() => handleApply(raid.raidId, 'official')} onQR={() => handleQR(raid.raidId, 'official')} />
                </motion.div>
              ))}
              {endedOfficial.length > 0 && (
                <div className="mt-2">
                  <h3 className="text-[13px] font-extrabold text-gray-900 mb-2 px-1">지난 클린업</h3>
                  {endedOfficial.slice(0, 3).map((raid, i) => (
                    <div key={raid.raidId} className={`flex items-center gap-3 py-2.5 ${i > 0 ? 'border-t border-gray-100' : ''}`}>
                      <div className={`w-2 h-2 rounded-full ${i < 2 ? 'bg-primary-500' : 'bg-mint-300'}`} />
                      <span className="flex-1 text-[12px] font-semibold text-gray-700">{raid.title}</span>
                      <span className="text-[11px] font-bold text-primary-500">+120점</span>
                    </div>
                  ))}
                </div>
              )}
              {activeOfficial.length === 0 && scheduledOfficial.length === 0 && (
                <div className="text-center py-16">
                  <span className="text-4xl block mb-3">🐢</span>
                  <p className="text-[14px] font-bold text-gray-400">예정된 클린업이 없어요</p>
                </div>
              )}
            </motion.div>
          )}

          {/* ─── 시민 클린업 ─── */}
          {tab === 'user' && (
            <motion.div key="user" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
              <div className="px-4 pt-3 pb-1">
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => { if (!isLoggedIn) { navigate(ROUTES.LOGIN); return } navigate(ROUTES.RAID_CREATE) }}
                  className="w-full py-3 rounded-xl bg-primary-500 text-white text-[13px] font-bold flex items-center justify-center gap-1.5 shadow-sm"
                >
                  <Plus size={18} /> 클린업 만들기
                </motion.button>
              </div>
              <div className="px-4 py-3 space-y-3">
                {activeUser.length > 0 && (
                  <>
                    <h3 className="text-[13px] font-extrabold text-gray-900 px-1">진행 중</h3>
                    {activeUser.map((r, i) => (
                      <motion.div key={r.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard raid={r} type="user" onDetail={() => navigate(buildRoute.raidDetail(r.raidId))} onApply={() => handleApply(r.raidId, 'user')} onQR={() => handleQR(r.raidId, 'user')} />
                      </motion.div>
                    ))}
                  </>
                )}
                {scheduledUser.length > 0 && (
                  <>
                    <h3 className="text-[13px] font-extrabold text-gray-900 px-1 mt-2">예정된 시민 클린업</h3>
                    {scheduledUser.map((r, i) => (
                      <motion.div key={r.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}>
                        <RaidCard raid={r} type="user" onDetail={() => navigate(buildRoute.raidDetail(r.raidId))} onApply={() => handleApply(r.raidId, 'user')} onQR={() => handleQR(r.raidId, 'user')} />
                      </motion.div>
                    ))}
                  </>
                )}
                {activeUser.length === 0 && scheduledUser.length === 0 && (
                  <div className="text-center py-16">
                    <span className="text-4xl block mb-3">👥</span>
                    <p className="text-[14px] font-bold text-gray-400">시민 클린업이 없어요</p>
                    <p className="text-[12px] font-medium text-gray-300 mt-1">직접 만들어보세요!</p>
                  </div>
                )}
              </div>
            </motion.div>
          )}

          {/* ─── 내 클린업 ─── */}
          {tab === 'mine' && (
            <motion.div key="mine" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
              <div className="flex gap-2 px-4 py-3 border-b border-gray-100">
                {[
                  { key: 'all' as const, label: '전체' },
                  { key: 'official' as const, label: '🐢 거북이' },
                  { key: 'user' as const, label: '👥 시민' },
                ].map((f) => (
                  <button key={f.key} onClick={() => setMineFilter(f.key)}
                    className={`px-3.5 py-1.5 rounded-full text-[11px] font-bold transition-all ${
                      mineFilter === f.key ? 'bg-primary-500 text-white' : 'bg-white text-gray-500 border border-gray-200'
                    }`}
                  >
                    {f.label}
                  </button>
                ))}
              </div>
              <div className="px-4 py-4">
                <h3 className="text-[13px] font-extrabold text-gray-900 mb-3 px-1">참여 예정</h3>
                {upcomingMyRaids.length > 0 ? upcomingMyRaids.map((raid, i) => (
                  <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}
                    onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                    className={`bg-white rounded-2xl border p-4 mb-2.5 cursor-pointer active:scale-[0.98] transition-all ${
                      raid.status === 'active' ? 'border-amber-200' : 'border-gray-100'
                    }`}
                  >
                    <div className="flex items-center gap-2 mb-1.5">
                      <span className={`px-2.5 py-1 rounded-full text-[10px] font-bold ${
                        raid.status === 'active' ? 'bg-amber-50 text-amber-700' : 'bg-gray-100 text-gray-500'
                      }`}>
                        {raid.status === 'active' ? '오늘 진행 중' : `예정 · ${dDay(raid.scheduledAt)}`}
                      </span>
                      <span className="text-[9px] font-bold text-primary-500 ml-auto">✓ 신청완료</span>
                    </div>
                    <p className="text-[14px] font-extrabold text-gray-900 mb-1">{raid.title}</p>
                    <p className="text-[11px] font-semibold text-gray-400"><MapPin size={12} className="inline -mt-0.5" /> {raid.location} · {raid.raidType === 'official' ? '🐢 거북이' : '👥 시민'}</p>
                    {raid.status === 'active' && (
                      <div className="mt-2.5 bg-amber-50 rounded-xl px-3 py-2 text-[11px] font-bold text-amber-700">
                        현장에서 QR을 찍어야 인증 완료돼요 📷
                      </div>
                    )}
                    {raid.status === 'scheduled' && (
                      <div className="mt-2.5 flex justify-end" onClick={(e) => e.stopPropagation()}>
                        <button
                          onClick={() => handleCancelRequest(raid)}
                          className="px-3.5 py-2 rounded-lg bg-red-50 text-red-600 text-[11px] font-bold"
                        >
                          신청 취소
                        </button>
                      </div>
                    )}
                  </motion.div>
                )) : (
                  <p className="text-[12px] font-medium text-gray-300 text-center py-4">예정된 클린업이 없어요</p>
                )}

                <h3 className="text-[13px] font-extrabold text-gray-900 mt-6 mb-3 px-1">참여 완료</h3>
                {completedMyRaids.length > 0 ? completedMyRaids.map((raid, i) => (
                  <motion.div key={raid.raidId} variants={fadeIn} initial="hidden" animate="visible" custom={i}
                    onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                    className="bg-white rounded-2xl border border-gray-100 p-4 mb-2.5 cursor-pointer opacity-85 active:scale-[0.98] transition-all"
                  >
                    <div className="flex items-center gap-2 mb-1.5">
                      <span className="px-2.5 py-1 rounded-full text-[10px] font-bold bg-primary-50 text-primary-700">완료 ✓</span>
                      <span className="text-[9px] font-semibold text-gray-400 ml-auto">{formatDate(raid.scheduledAt)} · {raid.raidType === 'official' ? '🐢 거북이' : '👥 시민'}</span>
                    </div>
                    <p className="text-[14px] font-extrabold text-gray-900 mb-1">{raid.title}</p>
                    <p className="text-[11px] font-semibold text-gray-400"><MapPin size={12} className="inline -mt-0.5" /> {raid.location}</p>
                    <div className="flex items-center justify-between mt-2.5">
                      <span className="text-[13px] font-extrabold text-primary-600">+120점 획득</span>
                      <span className="text-[11px] font-semibold text-gray-400">QR 인증 완료 · 기록 보기 →</span>
                    </div>
                  </motion.div>
                )) : (
                  <p className="text-[12px] font-medium text-gray-300 text-center py-4">완료된 클린업이 없어요</p>
                )}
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
        raidType={scanTarget?.raidType ?? 'official'}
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
