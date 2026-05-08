import { useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { recordApi } from '@/api/record'
import { participationApi } from '@/api/participation'
import { buildRoute } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import { Check, MapPin } from 'lucide-react'
import type { PagedResponse, RecordListItem } from '@/types'
import type { ParticipationPage } from '@/types/participation'
import backgroundPng from '@/assets/background.png'
import turtleDefaultImage from '@/assets/turtle_default.png'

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
  hidden: { opacity: 0, y: 16 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.05, duration: 0.4, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

export default function RecordListPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const initialTab = searchParams.get('tab') === 'user' ? 'user' : 'official'
  const [tab, setTab] = useState<'official' | 'user'>(initialTab)
  const [onlyMine, setOnlyMine] = useState(searchParams.get('mine') === '1')
  const currentUserId = useAuthStore((s) => s.user?.id ?? s.user?.userId ?? null)

  const { data: officialData, isLoading: loadingOfficial } = useQuery<PagedResponse<RecordListItem>>({
    queryKey: ['record', 'official'],
    queryFn: () => recordApi.getOfficialRecords({ page: 0, size: 50 }),
  })

  const { data: userData, isLoading: loadingUser } = useQuery<PagedResponse<RecordListItem>>({
    queryKey: ['record', 'citizen'],
    queryFn: () => recordApi.getCitizenRecords({ page: 0, size: 50 }),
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
  const isLoading = tab === 'official' ? loadingOfficial : loadingUser
  const filteredUserRaids = useMemo(() => {
    if (!onlyMine || !currentUserId) {
      return userRaids
    }

    return userRaids.filter((raid) =>
      raid.hostUserId === currentUserId || myCitizenRaidIds.has(raid.raidId),
    )
  }, [currentUserId, myCitizenRaidIds, onlyMine, userRaids])
  const raids = tab === 'official' ? officialRaids : filteredUserRaids

  const totalCollected = officialRaids.reduce((s, r) => s + r.collectedCount, 0)
  const officialParticipants = officialRaids.reduce((s, r) => s + r.participantCount, 0)
  const userParticipants = userRaids.reduce((s, r) => s + r.participantCount, 0)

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

      <motion.section
        initial={{ opacity: 0, y: 18, scale: 0.985 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.55, ease: [0.25, 0.46, 0.45, 0.94] }}
        className="relative z-10 px-4 pt-4"
      >
        <div className="rounded-[30px] border border-white/45 bg-white/44 px-5 py-5 backdrop-blur-xl shadow-[0_24px_60px_rgba(15,118,110,0.12)]">
          <div className="flex items-start justify-between gap-4">
            <div>
              <h1 className="text-[24px] font-extrabold leading-tight text-slate-900">
                거북이와 여러분이 남긴
                <br />
                플로깅 기록
              </h1>
              <p className="mt-2 text-[13px] font-medium leading-relaxed text-slate-600">
                지난 활동 기록과 참여 이력을 한눈에 확인해보세요.
              </p>
            </div>
            <div className="shrink-0 rounded-[26px] border border-white/45 bg-gradient-to-br from-emerald-300/45 via-white/35 to-sky-300/35 px-4 py-3 text-center shadow-[0_12px_30px_rgba(14,165,233,0.18)]">
              <img
                src={turtleDefaultImage}
                alt="거북이"
                className="mx-auto h-[44px] w-[44px] object-contain"
              />
              <div className="mt-1 text-[11px] font-bold text-slate-700">
                기록 보기
              </div>
            </div>
          </div>
        </div>
      </motion.section>

      <motion.div
        initial={{ opacity: 0, y: -10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5 }}
        className="mx-4 mt-4 rounded-[28px] border border-white/45 p-5 text-center backdrop-blur-xl shadow-[0_20px_48px_rgba(15,118,110,0.12)]"
        style={{
          background:
            tab === 'official'
              ? 'linear-gradient(135deg, rgba(209,250,229,0.88), rgba(134,239,172,0.74), rgba(110,231,183,0.62))'
              : 'linear-gradient(135deg, rgba(219,234,254,0.8), rgba(186,230,253,0.74), rgba(165,243,252,0.62))',
        }}
      >
        <div className="mb-4 flex items-center justify-center">
          <span className="text-[12px] font-bold text-slate-600">지금까지의 기록</span>
        </div>
        {tab === 'official' ? (
          <div className="grid grid-cols-3">
            <div>
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{totalCollected.toLocaleString()}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">총 수거량</p>
            </div>
            <div className="border-x border-slate-200/70">
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{officialRaids.length}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">총 플로깅</p>
            </div>
            <div>
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{officialParticipants.toLocaleString()}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">총 참여자</p>
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-3">
            <div>
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{userRaids.length}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">총 플로깅</p>
            </div>
            <div className="border-x border-slate-200/70">
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{userParticipants.toLocaleString()}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">총 참여자</p>
            </div>
            <div>
              <p className="text-[26px] font-extrabold leading-none text-slate-900">{new Set(userRaids.map((r) => r.hostNickname)).size}</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-500">주최자 수</p>
            </div>
          </div>
        )}
      </motion.div>

      <div className="mx-4 mt-4 flex rounded-[20px] border border-white/40 bg-white/48 p-1.5 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-md">
        {[
          { key: 'official' as const, emoji: '🐢', label: '터틀 플로깅', count: officialRaids.length },
          { key: 'user' as const, emoji: '👥', label: '에코 플로깅', count: userRaids.length },
        ].map((t) => (
          <button
            key={t.key}
            onClick={() => setTab(t.key)}
            className={`relative flex-1 rounded-[16px] py-2.5 text-center text-[12px] font-bold transition-all ${
              tab === t.key
                ? 'border border-white/50 bg-white/78 text-slate-900 shadow-[0_10px_24px_rgba(15,23,42,0.08)]'
                : 'text-slate-400'
            }`}
          >
            <span className="mr-1 text-[15px]">{t.emoji}</span>
            {t.label}
            <span className={`ml-1 text-[10px] ${tab === t.key ? 'text-primary-500' : 'text-slate-300'}`}>
              {t.count}
            </span>
          </button>
        ))}
      </div>

      {tab === 'user' && currentUserId && (
        <div className="mx-4 mt-3">
          <button
            type="button"
            onClick={() => setOnlyMine((prev) => !prev)}
            className="flex w-full items-center gap-3 rounded-[18px] border border-white/40 bg-white/52 px-4 py-3 text-left shadow-[0_12px_28px_rgba(15,23,42,0.05)] transition-all"
          >
            <span
              className={`flex h-5 w-5 items-center justify-center rounded-md border transition-all ${
                onlyMine
                  ? 'border-primary-500 bg-primary-500 text-white'
                  : 'border-slate-300 bg-white text-transparent'
              }`}
            >
              <Check size={12} strokeWidth={3} />
            </span>
            <span className={`text-[12px] font-bold ${onlyMine ? 'text-primary-700' : 'text-slate-500'}`}>
              내가 참여한 플로깅만 보기
            </span>
          </button>
        </div>
      )}

      <div className="relative z-10 flex-1 px-4 pb-24 pt-3">
        <AnimatePresence mode="wait">
          <motion.div
            key={tab}
            initial={{ opacity: 0, x: tab === 'official' ? -20 : 20 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0, x: tab === 'official' ? 20 : -20 }}
            transition={{ duration: 0.25 }}
          >
            {isLoading ? (
              <div className="space-y-3">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="h-20 animate-pulse rounded-[24px] border border-white/40 bg-white/58 backdrop-blur-md" />
                ))}
              </div>
            ) : raids.length === 0 ? (
              <div className="flex flex-col items-center justify-center rounded-[28px] border border-white/40 bg-white/52 py-20 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
                <span className="mb-3 text-4xl">📋</span>
                <p className="text-[14px] font-bold text-slate-500">아직 기록이 없어요</p>
                <p className="mt-1 text-[12px] font-medium text-slate-400">플로깅에 참여하면 기록이 쌓여요</p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {raids.map((raid, i) => (
                  <motion.div
                    key={raid.raidId}
                    variants={listItem}
                    initial="hidden"
                    animate="visible"
                    custom={i}
                    onClick={() => {
                      if (tab === 'official') navigate(buildRoute.recordDetail(raid.raidId))
                      else navigate(buildRoute.userRecord(raid.raidId))
                    }}
                    className="cursor-pointer rounded-[24px] border border-white/45 bg-white/58 p-4 backdrop-blur-lg shadow-[0_18px_40px_rgba(15,23,42,0.08)] transition-all hover:-translate-y-0.5 hover:shadow-[0_20px_42px_rgba(15,23,42,0.1)] active:scale-[0.98]"
                  >
                    <div>
                      <div className="min-w-0 flex-1">
                        <div className="mb-0.5 flex items-center gap-2">
                          <p className="truncate text-[14px] font-extrabold text-slate-900">{raid.title}</p>
                          <span className="flex-shrink-0 text-[10px] font-semibold text-slate-300">{timeAgo(raid.scheduledAt)}</span>
                        </div>
                        <p className="truncate text-[11px] font-semibold text-slate-500">
                          {tab === 'official'
                            ? `${formatDate(raid.scheduledAt)} · ${raid.location}`
                            : `${formatDate(raid.scheduledAt)} · by ${raid.hostNickname ?? '알 수 없음'}`}
                        </p>
                      </div>
                    </div>

                    <div className="mt-3 flex items-center gap-4 border-t border-white/45 pt-3">
                      {tab === 'official' ? (
                        <>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px]">♻️</span>
                            <span className="text-[12px] font-bold text-primary-600">{raid.collectedCount}개 수거</span>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px] opacity-50 grayscale">👥</span>
                            <span className="text-[12px] font-semibold text-slate-500">{raid.participantCount}명 참여</span>
                          </div>
                        </>
                      ) : (
                        <>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px] opacity-50 grayscale">👥</span>
                            <span className="text-[12px] font-bold text-primary-600">{raid.participantCount}명 참여</span>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <MapPin size={11} className="text-slate-300" />
                            <span className="truncate text-[12px] font-semibold text-slate-500">{raid.location}</span>
                          </div>
                        </>
                      )}
                      <span className="ml-auto text-[14px] text-slate-300">›</span>
                    </div>
                  </motion.div>
                ))}
              </div>
            )}
          </motion.div>
        </AnimatePresence>
      </div>
    </div>
  )
}
