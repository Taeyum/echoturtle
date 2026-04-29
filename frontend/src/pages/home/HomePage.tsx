import { useState, useEffect, useRef } from 'react'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { homeApi } from '@/api/home'
import { participationApi } from '@/api/participation'
import { useAuthStore } from '@/stores/useAuthStore'
import { formatCount } from '@/utils/format'
import { useTurtleSocket } from '@/hooks/useTurtleSocket'
import type { HomeStatus } from '@/types'
import type { ParticipationHistoryItem } from '@/types/participation'
import MapSection from '@/components/home/MapSection'
import StatRow from '@/components/home/StatRow'
import LiveRaidCard from '@/components/home/LiveRaidCard'
import IdleSection from '@/components/home/IdleSection'
import UpcomingRaidCard from '@/components/home/UpcomingRaidCard'
import CitizenRaidScroll from '@/components/home/CitizenRaidScroll'
import backgroundPng from '@/assets/background.png'
import turtleDefaultImage from '@/assets/turtle_default.png'

export default function HomePage() {
  const [collectToast, setCollectToast] = useState<string | null>(null)
  const hasShownCollectToast = useRef(false)
  const user = useAuthStore((state) => state.user)

  const { data, isLoading } = useQuery<HomeStatus>({
    queryKey: ['home', 'active'],
    queryFn: () => homeApi.getActive(),
  })

  const { data: myParticipations } = useQuery<ParticipationHistoryItem[]>({
    queryKey: ['participations', 'home-upcoming'],
    queryFn: async () => {
      const response = await participationApi.getMyHistory({ page: 0, size: 100 })
      return response.data.items
    },
    enabled: !!user,
  })

  const isActive = data?.raid.isActive ?? false

  const { turtles, lastCollect } = useTurtleSocket({
    initialTurtles: data?.turtles ?? [],
    enabled: isActive,
  })

  // trash_collected 토스트
  useEffect(() => {
    if (!lastCollect) return
    if (hasShownCollectToast.current) return
    hasShownCollectToast.current = true
    setCollectToast(lastCollect.motivationMessage)
    const t = setTimeout(() => setCollectToast(null), 4000)
    return () => clearTimeout(t)
  }, [lastCollect])

  if (isLoading || !data) {
    return <HomePageSkeleton />
  }

  const { raid, summary, activeUserRaids } = data
  const appliedRaidIds = new Set(
    (myParticipations ?? [])
      .filter((item) => item.status !== 'CANCELLED')
      .map((item) => item.raidId),
  )

  return (
    <div
      className="relative flex flex-col min-h-full overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/45 blur-3xl" />
        <div className="absolute top-28 left-[-48px] h-36 w-36 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-56px] top-40 h-44 w-44 rounded-full bg-sky-200/35 blur-3xl" />
      </div>

      <motion.section
        initial={{ opacity: 0, y: 18, scale: 0.985 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.55, ease: [0.25, 0.46, 0.45, 0.94] }}
        className="relative z-10 px-4 pt-4 pb-3"
      >
        <div className="rounded-[30px] border border-white/45 bg-white/44 px-5 py-5 backdrop-blur-xl shadow-[0_24px_60px_rgba(15,118,110,0.12)]">
          <div className="flex items-start justify-between gap-4">
            <div>
              <h2 className="text-[24px] font-extrabold leading-tight text-slate-900">
                거북이와 함께하는
                <br />
                오늘의 클린업
              </h2>
              <p className="mt-2 text-[13px] font-medium leading-relaxed text-slate-600">
                진행 중인 활동과 참여 가능한 클린업 정보를 확인해보세요.
              </p>
            </div>
            <div className="shrink-0 rounded-[26px] border border-white/45 bg-gradient-to-br from-emerald-300/45 via-white/35 to-sky-300/35 px-4 py-3 text-center shadow-[0_12px_30px_rgba(14,165,233,0.18)]">
              <img
                src={turtleDefaultImage}
                alt="거북이"
                className="mx-auto h-[44px] w-[44px] object-contain"
              />
              <div className="mt-1 text-[11px] font-bold text-slate-700">
                {isActive ? '수거 중' : '대기 중'}
              </div>
            </div>
          </div>
        </div>
      </motion.section>

      {/* ===== Active State ===== */}
      {isActive && (
        <>
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, delay: 0.08 }}
          >
            <MapSection turtles={turtles} />
          </motion.div>

          {raid.currentRaid && <LiveRaidCard raid={raid.currentRaid} />}

          {/* Motivation */}
          <p className="mx-4 mt-4 rounded-[24px] border border-white/35 bg-white/46 px-4 py-5 text-center text-[13px] font-semibold leading-relaxed text-slate-500 backdrop-blur-md shadow-[0_14px_34px_rgba(15,23,42,0.06)]">
            오늘 거북이가 바다거북 {formatCount(summary.collectedCount)}마리를 지켰어요
          </p>
        </>
      )}

      {/* ===== Idle State ===== */}
      {!isActive && (
        <>
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, delay: 0.08 }}
          >
            <IdleSection />
          </motion.div>

          <StatRow
            items={[
              { value: summary.collectedCount, label: '누적 수거량', color: 'text-primary-600' },
              { value: summary.participantCount, label: '누적 참여자', color: 'text-ocean-600' },
            ]}
          />

          {raid.upcomingRaid && (
            <UpcomingRaidCard
              raid={raid.upcomingRaid}
              isApplied={appliedRaidIds.has(raid.upcomingRaid.raidId)}
            />
          )}

          <CitizenRaidScroll raids={activeUserRaids} />

          {/* Motivation */}
          <p className="mx-4 mt-2 mb-4 rounded-[24px] border border-white/35 bg-white/46 px-4 py-5 text-center text-[13px] font-semibold leading-relaxed text-slate-500 backdrop-blur-md shadow-[0_14px_34px_rgba(15,23,42,0.06)]">
            지금까지 거북이가 바다거북 {formatCount(summary.collectedCount)}마리를 지켰어요
          </p>
        </>
      )}

      {/* trash_collected 실시간 토스트 */}
      <AnimatePresence>
        {collectToast && (
          <motion.div
            initial={{ opacity: 0, y: 20, x: '-50%' }}
            animate={{ opacity: 1, y: 0, x: '-50%' }}
            exit={{ opacity: 0, y: 20, x: '-50%' }}
            transition={{ type: 'spring', stiffness: 400, damping: 28 }}
            className="fixed bottom-24 left-1/2 z-50 bg-gray-900 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2 whitespace-nowrap"
          >
            ♻️ {collectToast}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

/** Loading skeleton */
function HomePageSkeleton() {
  return (
    <div className="flex flex-col min-h-full animate-pulse bg-[#eef9f5]">
      {/* TopBar */}
      <div className="px-4 pt-4">
        <div className="rounded-[30px] border border-white/40 bg-white/50 p-5 backdrop-blur-xl">
          <div className="h-4 w-28 rounded-full bg-gray-200/80" />
          <div className="mt-3 h-6 w-44 rounded-lg bg-gray-200/80" />
          <div className="mt-2 h-4 w-56 rounded-lg bg-gray-100/90" />
        </div>
      </div>

      {/* Map placeholder */}
      <div className="mx-4 mt-3 h-[236px] rounded-[28px] border border-white/40 bg-white/55" />

      {/* Stat row */}
      <div className="mx-4 mt-3 grid grid-cols-3 gap-3">
        {[0, 1, 2].map((i) => (
          <div key={i} className="rounded-[22px] border border-white/40 bg-white/55 py-4 flex flex-col items-center gap-2">
            <div className="w-12 h-5 bg-gray-200 rounded" />
            <div className="w-16 h-3 bg-gray-100 rounded" />
          </div>
        ))}
      </div>

      {/* Card placeholder */}
      <div className="mx-4 mt-3 h-52 rounded-[28px] border border-white/40 bg-white/55" />
    </div>
  )
}
