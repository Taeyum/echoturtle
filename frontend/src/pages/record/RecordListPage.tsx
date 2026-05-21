import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { CalendarDays, Check, ChevronLeft, ChevronRight, MapPin, Recycle, Users } from 'lucide-react'
import { recordApi } from '@/api/record'
import { participationApi } from '@/api/participation'
import { ROUTES, buildRoute } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import type { PagedResponse, RecordListItem } from '@/types'
import type { ParticipationPage } from '@/types/participation'
import backgroundPng from '@/assets/background.png'

function formatDate(d: string) {
  const date = new Date(d)
  const month = date.getMonth() + 1
  const day = date.getDate()
  return `${month}월 ${day}일`
}

function timeAgo(d: string) {
  const diff = Date.now() - new Date(d).getTime()
  const days = Math.floor(diff / 86400000)
  if (days === 0) return '오늘'
  if (days === 1) return '어제'
  if (days < 7) return `${days}일 전`
  if (days < 30) return `${Math.floor(days / 7)}주 전`
  return `${Math.floor(days / 30)}개월 전`
}

const listItem = {
  hidden: { opacity: 0, y: 14 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.04, duration: 0.35, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

const RECORD_PAGE_SIZE = 5

function StatItem({ value, label, tone }: { value: string | number; label: string; tone: string }) {
  return (
    <div className="min-w-0 text-center">
      <p className={`text-[24px] font-black leading-none tracking-[-0.04em] ${tone}`}>{value}</p>
      <p className="mt-1.5 text-[11px] font-bold text-slate-500">{label}</p>
    </div>
  )
}

export default function RecordListPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const initialTab = searchParams.get('tab') === 'user' ? 'user' : 'official'
  const [tab, setTab] = useState<'official' | 'user'>(initialTab)
  const [onlyMine, setOnlyMine] = useState(searchParams.get('mine') === '1')
  const [officialPage, setOfficialPage] = useState(0)
  const [userPage, setUserPage] = useState(0)
  const returnToRaidMine = searchParams.get('returnTo') === 'raidMine'
  const currentUserId = useAuthStore((s) => s.user?.id ?? s.user?.userId ?? null)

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

  useEffect(() => {
    resetListScroll()
  }, [])

  const { data: officialData, isLoading: loadingOfficial } = useQuery<PagedResponse<RecordListItem>>({
    queryKey: ['record', 'official', onlyMine ? 0 : officialPage, onlyMine],
    queryFn: () => recordApi.getOfficialRecords({ page: onlyMine ? 0 : officialPage, size: onlyMine ? 50 : RECORD_PAGE_SIZE }),
  })

  const { data: userData, isLoading: loadingUser } = useQuery<PagedResponse<RecordListItem>>({
    queryKey: ['record', 'citizen', onlyMine ? 0 : userPage, onlyMine],
    queryFn: () => recordApi.getCitizenRecords({ page: onlyMine ? 0 : userPage, size: onlyMine ? 50 : RECORD_PAGE_SIZE }),
  })

  const { data: myHistory } = useQuery<{ data: ParticipationPage }>({
    queryKey: ['participation', 'my-history', currentUserId],
    queryFn: () => participationApi.getMyHistory({ page: 0, size: 200 }),
    enabled: !!currentUserId,
  })

  const officialRaids = useMemo(
    () => [...(officialData?.items ?? [])].sort((a, b) => Date.parse(b.scheduledAt) - Date.parse(a.scheduledAt)),
    [officialData?.items],
  )
  const userRaids = useMemo(
    () => [...(userData?.items ?? [])].sort((a, b) => Date.parse(b.scheduledAt) - Date.parse(a.scheduledAt)),
    [userData?.items],
  )
  const myCitizenRaidIds = useMemo(() => {
    const items = myHistory?.data.items ?? []
    return new Set(
      items
        .filter((item) => item.status !== 'CANCELLED' && item.raid.type === 'CITIZEN')
        .map((item) => item.raidId),
    )
  }, [myHistory?.data.items])
  const myOfficialRaidIds = useMemo(() => {
    const items = myHistory?.data.items ?? []
    return new Set(
      items
        .filter((item) => item.status !== 'CANCELLED' && item.raid.type === 'OFFICIAL')
        .map((item) => item.raidId),
    )
  }, [myHistory?.data.items])
  const isLoading = tab === 'official' ? loadingOfficial : loadingUser
  const filteredOfficialRaids = useMemo(() => {
    if (!onlyMine || !currentUserId) return officialRaids
    return officialRaids.filter((raid) => myOfficialRaidIds.has(raid.raidId))
  }, [currentUserId, myOfficialRaidIds, officialRaids, onlyMine])
  const filteredUserRaids = useMemo(() => {
    if (!onlyMine || !currentUserId) return userRaids
    return userRaids.filter((raid) => raid.hostUserId === currentUserId || myCitizenRaidIds.has(raid.raidId))
  }, [currentUserId, myCitizenRaidIds, onlyMine, userRaids])
  const raids = tab === 'official' ? filteredOfficialRaids : filteredUserRaids
  const currentPage = tab === 'official' ? officialPage : userPage
  const officialTotalCount = onlyMine ? filteredOfficialRaids.length : (officialData?.totalCount ?? filteredOfficialRaids.length)
  const userTotalCount = onlyMine ? filteredUserRaids.length : (userData?.totalCount ?? filteredUserRaids.length)
  const totalCount = tab === 'official' ? officialTotalCount : userTotalCount
  const totalPages = Math.max(1, Math.ceil(totalCount / RECORD_PAGE_SIZE))
  const pagedRaids = onlyMine
    ? raids.slice(currentPage * RECORD_PAGE_SIZE, currentPage * RECORD_PAGE_SIZE + RECORD_PAGE_SIZE)
    : raids

  const totalCollected = officialRaids.reduce((s, r) => s + r.collectedCount, 0)
  const officialParticipants = officialRaids.reduce((s, r) => s + r.participantCount, 0)
  const userParticipants = userRaids.reduce((s, r) => s + r.participantCount, 0)
  const uniqueHosts = new Set(userRaids.map((r) => r.hostNickname).filter(Boolean)).size
  const tabTone =
    tab === 'official'
      ? {
          badge: 'bg-primary-50 text-primary-700',
          selected: 'bg-gradient-to-r from-primary-600 to-emerald-500 text-white shadow-[0_10px_24px_rgba(15,118,110,0.18)]',
        }
      : {
          badge: 'bg-sky-50 text-ocean-700',
          selected: 'bg-gradient-to-r from-ocean-600 to-sky-400 text-white shadow-[0_10px_24px_rgba(14,116,144,0.18)]',
        }

  useEffect(() => {
    const officialTotalPages = Math.max(1, Math.ceil(officialTotalCount / RECORD_PAGE_SIZE))
    const userTotalPages = Math.max(1, Math.ceil(userTotalCount / RECORD_PAGE_SIZE))

    setOfficialPage((page) => Math.min(page, officialTotalPages - 1))
    setUserPage((page) => Math.min(page, userTotalPages - 1))
  }, [officialTotalCount, userTotalCount])

  function updateRecordSearch(nextTab: 'official' | 'user', nextOnlyMine = onlyMine) {
    const next = new URLSearchParams()
    if (nextTab === 'user') next.set('tab', 'user')
    if (nextOnlyMine) next.set('mine', '1')
    if (returnToRaidMine) next.set('returnTo', 'raidMine')
    setSearchParams(next, { replace: true })
  }

  function handleTabChange(nextTab: 'official' | 'user') {
    setTab(nextTab)
    resetListScroll()
    updateRecordSearch(nextTab, onlyMine)
  }

  function handleOnlyMineToggle() {
    const nextOnlyMine = !onlyMine
    setOnlyMine(nextOnlyMine)
    setOfficialPage(0)
    setUserPage(0)
    resetListScroll()
    updateRecordSearch(tab, nextOnlyMine)
  }

  function handlePageChange(nextPage: number) {
    if (tab === 'official') setOfficialPage(nextPage)
    else setUserPage(nextPage)
    resetListScroll()
  }

  return (
    <div
      ref={scrollRef}
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.98) 0%, rgba(237,249,255,0.96) 32%, rgba(248,250,252,0.99) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-28 left-1/2 h-72 w-72 -translate-x-1/2 rounded-full bg-white/55 blur-3xl" />
        <div className="absolute left-[-56px] top-28 h-40 w-40 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-60px] top-52 h-48 w-48 rounded-full bg-sky-200/40 blur-3xl" />
      </div>

      <motion.section
        initial={{ opacity: 0, y: 16 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: [0.25, 0.46, 0.45, 0.94] }}
        className="relative z-10 px-5 pt-6"
      >
        <p className="text-[12px] font-black tracking-[-0.02em] text-primary-700">기록</p>
        <h1 className="mt-2 text-[28px] font-black leading-[1.12] tracking-[-0.06em] text-slate-900">
          우리가 남긴 플로깅 기록
        </h1>
        <p className="mt-3 text-[13px] font-semibold leading-relaxed text-slate-500">
          완료된 활동과 참여 이력을 모아봤어요.
        </p>
      </motion.section>

      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, delay: 0.08 }}
        className="relative z-10 mx-4 mt-5 rounded-[26px] border border-white/55 bg-white/58 p-4 shadow-[0_18px_48px_rgba(15,118,110,0.11)] backdrop-blur-xl"
      >
        <div className="mb-4 flex items-center justify-between">
          <span className="text-[12px] font-black text-slate-700">지금까지의 기록</span>
          <span className={`rounded-full px-3 py-1 text-[10px] font-black ${tabTone.badge}`}>
            {tab === 'official' ? '터틀 플로깅' : '에코 플로깅'}
          </span>
        </div>
        {tab === 'official' ? (
          <div className="grid grid-cols-3 divide-x divide-slate-200/70">
            <StatItem value={totalCollected.toLocaleString()} label="수거량" tone="text-primary-700" />
            <StatItem value={officialTotalCount} label="플로깅" tone="text-emerald-900" />
            <StatItem value={officialParticipants.toLocaleString()} label="참여자" tone="text-ocean-700" />
          </div>
        ) : (
          <div className="grid grid-cols-3 divide-x divide-slate-200/70">
            <StatItem value={userTotalCount} label="플로깅" tone="text-primary-700" />
            <StatItem value={userParticipants.toLocaleString()} label="참여자" tone="text-emerald-900" />
            <StatItem value={uniqueHosts} label="주최자" tone="text-ocean-700" />
          </div>
        )}
      </motion.div>

      <div className="relative z-10 mx-4 mt-4 flex rounded-[18px] border border-white/55 bg-white/52 p-1.5 shadow-[0_12px_30px_rgba(15,23,42,0.06)] backdrop-blur-xl">
        {[
          {
            key: 'official' as const,
            label: '터틀 플로깅',
            count: officialTotalCount,
            selected:
              'bg-gradient-to-r from-primary-600 to-emerald-500 text-white shadow-[0_10px_24px_rgba(15,118,110,0.18)]',
            inactive: 'text-primary-700/55',
            countText: 'text-primary-200',
          },
          {
            key: 'user' as const,
            label: '에코 플로깅',
            count: userTotalCount,
            selected:
              'bg-gradient-to-r from-ocean-600 to-sky-400 text-white shadow-[0_10px_24px_rgba(14,116,144,0.18)]',
            inactive: 'text-ocean-700/55',
            countText: 'text-sky-100',
          },
        ].map((t) => (
          <button
            key={t.key}
            type="button"
            onClick={() => handleTabChange(t.key)}
            className={`flex-1 rounded-[14px] px-2 py-2.5 text-center text-[12px] font-black tracking-[-0.02em] transition-all ${
              tab === t.key ? t.selected : t.inactive
            }`}
          >
            {t.label}
            <span className={`ml-1 text-[10px] ${tab === t.key ? t.countText : 'text-slate-300'}`}>
              {t.count}
            </span>
          </button>
        ))}
      </div>

      {currentUserId && (
        <div className="relative z-10 mx-4 mt-3">
          <button
            type="button"
            onClick={handleOnlyMineToggle}
            className="flex w-full items-center gap-3 rounded-[18px] border border-white/55 bg-white/54 px-4 py-3 text-left shadow-[0_12px_28px_rgba(15,23,42,0.05)] backdrop-blur-xl transition-all active:scale-[0.99]"
          >
            <span
              className={`flex h-5 w-5 items-center justify-center rounded-md border transition-all ${
                onlyMine
                  ? 'border-primary-600 bg-primary-600 text-white'
                  : 'border-slate-300 bg-white/80 text-transparent'
              }`}
            >
              <Check size={12} strokeWidth={3} />
            </span>
            <span className={`text-[12px] font-black ${onlyMine ? 'text-primary-700' : 'text-slate-500'}`}>
              내가 참여한 플로깅만 보기
            </span>
          </button>
        </div>
      )}

      <div className="relative z-10 flex-1 px-4 pb-24 pt-3">
        <AnimatePresence mode="wait">
          <motion.div
            key={tab}
            initial={{ opacity: 0, x: tab === 'official' ? -16 : 16 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0, x: tab === 'official' ? 16 : -16 }}
            transition={{ duration: 0.22 }}
          >
            {isLoading ? (
              <div className="space-y-2.5">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="h-[92px] animate-pulse rounded-[22px] border border-white/45 bg-white/58 backdrop-blur-md" />
                ))}
              </div>
            ) : raids.length === 0 ? (
              <div className="rounded-[26px] border border-white/55 bg-white/56 px-6 py-16 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
                <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-600 text-white">
                  <CalendarDays size={20} />
                </div>
                <p className="text-[14px] font-black text-slate-600">아직 기록이 없어요</p>
                <p className="mt-1 text-[12px] font-semibold text-slate-400">플로깅에 참여하면 기록이 쌓여요</p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {pagedRaids.map((raid, i) => (
                  <motion.button
                    key={raid.raidId}
                    type="button"
                    variants={listItem}
                    initial="hidden"
                    animate="visible"
                    custom={i}
                    onClick={() => {
                      const backTo = returnToRaidMine
                        ? `${ROUTES.RAID}?tab=mine`
                        : tab === 'official'
                          ? ROUTES.RECORD_LIST
                          : `/record?tab=user${onlyMine ? '&mine=1' : ''}`
                      if (tab === 'official') navigate(buildRoute.recordDetail(raid.raidId), { state: { from: backTo } })
                      else navigate(buildRoute.userRecord(raid.raidId), {
                        state: { from: backTo },
                      })
                    }}
                    className="w-full rounded-[22px] border border-white/55 bg-white/62 p-4 text-left shadow-[0_14px_34px_rgba(15,23,42,0.07)] backdrop-blur-xl transition-all active:scale-[0.985]"
                  >
                    <div className="flex items-start gap-3">
                      <div
                        className={`mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-2xl text-white ${
                          tab === 'official'
                            ? 'bg-gradient-to-br from-primary-600 to-emerald-400 shadow-[0_8px_18px_rgba(15,118,110,0.16)]'
                            : 'bg-gradient-to-br from-ocean-600 to-sky-400 shadow-[0_8px_18px_rgba(14,116,144,0.16)]'
                        }`}
                      >
                        {tab === 'official' ? <Recycle size={18} /> : <Users size={18} />}
                      </div>
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-2">
                          <p className="truncate text-[15px] font-black tracking-[-0.03em] text-slate-900">{raid.title}</p>
                          <span className="shrink-0 text-[10px] font-bold text-slate-300">{timeAgo(raid.scheduledAt)}</span>
                        </div>
                        <p className="mt-1 truncate text-[11px] font-bold text-slate-500">
                          {tab === 'official'
                            ? `${formatDate(raid.scheduledAt)} · ${raid.location}`
                            : `${formatDate(raid.scheduledAt)} · ${raid.hostNickname ?? '알 수 없음'}`}
                        </p>
                      </div>
                      <ChevronRight size={18} className="mt-2 shrink-0 text-slate-300" />
                    </div>

                    <div className="mt-3 flex items-center gap-3 border-t border-slate-100 pt-3">
                      {tab === 'official' ? (
                        <>
                          <span className="rounded-full bg-primary-50 px-2.5 py-1 text-[11px] font-black text-primary-700">
                            {raid.collectedCount}개 수거
                          </span>
                          <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-bold text-slate-500">
                            {raid.participantCount}명 참여
                          </span>
                        </>
                      ) : (
                        <>
                          <span className="rounded-full bg-primary-50 px-2.5 py-1 text-[11px] font-black text-primary-700">
                            {raid.participantCount}명 참여
                          </span>
                          <span className="flex min-w-0 items-center gap-1 rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-bold text-slate-500">
                            <MapPin size={11} />
                            <span className="truncate">{raid.location}</span>
                          </span>
                        </>
                      )}
                    </div>
                  </motion.button>
                ))}
                {totalPages > 1 && (
                  <div className="flex items-center justify-center gap-3 pt-2">
                    <button
                      type="button"
                      onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
                      disabled={currentPage === 0}
                      className="flex h-9 w-9 items-center justify-center rounded-full border border-white/60 bg-white/70 text-slate-500 shadow-[0_8px_18px_rgba(15,23,42,0.06)] disabled:opacity-35"
                      aria-label="이전 페이지"
                    >
                      <ChevronLeft size={17} />
                    </button>
                    <span className="min-w-[58px] rounded-full bg-white/70 px-3 py-2 text-center text-[12px] font-black text-slate-600 shadow-[0_8px_18px_rgba(15,23,42,0.05)]">
                      {currentPage + 1} / {totalPages}
                    </span>
                    <button
                      type="button"
                      onClick={() => handlePageChange(Math.min(totalPages - 1, currentPage + 1))}
                      disabled={currentPage + 1 >= totalPages}
                      className="flex h-9 w-9 items-center justify-center rounded-full border border-white/60 bg-white/70 text-slate-500 shadow-[0_8px_18px_rgba(15,23,42,0.06)] disabled:opacity-35"
                      aria-label="다음 페이지"
                    >
                      <ChevronRight size={17} />
                    </button>
                  </div>
                )}
              </div>
            )}
          </motion.div>
        </AnimatePresence>
      </div>
    </div>
  )
}
