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
import waitingTurtleImage from '@/assets/waiting_turtle.png'
import movingTurtleImage from '@/assets/moving_turtle.png'
import backgroundPng from '@/assets/background.png'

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
  const statusImage = isActive ? movingTurtleImage : waitingTurtleImage
  const statusLabel = isActive ? '수거 중' : '대기 중'
  const statusTextClass = isActive ? 'text-emerald-700' : 'text-primary-700'
  const appliedRaidIds = new Set(
    (myParticipations ?? [])
      .filter((item) => item.status !== 'CANCELLED')
      .map((item) => item.raidId),
  )

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5] pb-24"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-80 w-80 -translate-x-1/2 rounded-full bg-white/70 blur-3xl" />
        <div className="absolute bottom-[-120px] left-1/2 h-96 w-96 -translate-x-1/2 rounded-full bg-sky-300/35 blur-3xl" />
      </div>

      <motion.section
        initial={{ opacity: 0, y: 18, scale: 0.985 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.55, ease: [0.25, 0.46, 0.45, 0.94] }}
        className="relative z-10 px-6 pb-6 pt-9"
      >
        <div className="flex items-center gap-10">
          <div className="min-w-0">
            <p className="mb-2 text-[12px] font-extrabold text-emerald-700">
              {isActive ? '현재 진행 중' : '오늘의 홈'}
            </p>
            <h2 className="font-hero-title text-[31px] font-black leading-tight tracking-[-0.045em] text-gray-950 drop-shadow-[0_1px_0_rgba(255,255,255,0.45)]">
              거북이와 함께하는
              <br />
              오늘의 플로깅
            </h2>
          </div>
          <div className="relative mt-5 -translate-x-2 shrink-0 text-center">
            <div className="mx-auto flex h-[54px] w-[60px] items-center justify-center overflow-visible rounded-[18px]">
              <img
                src={statusImage}
                alt={statusLabel}
                className="h-[54px] w-[60px] scale-[1.35] rounded-[18px] object-cover object-center drop-shadow-[0_10px_18px_rgba(15,118,110,0.18)]"
              />
            </div>
            <div className={`mt-1.5 text-[13px] font-extrabold ${statusTextClass}`}>
              <span className="animate-status-label" data-label={statusLabel} aria-label={statusLabel} />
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
            <MapSection
              turtles={turtles}
              cleanupLocation={raid.currentRaid ? {
                lat: raid.currentRaid.lat,
                lng: raid.currentRaid.lng,
                name: raid.currentRaid.location,
              } : null}
            />
          </motion.div>

          {raid.currentRaid && <LiveRaidCard raid={raid.currentRaid} />}

          {/* Motivation */}
          <p className="mx-5 mt-4 text-center text-[13px] font-bold leading-relaxed text-gray-500">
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
          <p className="mx-5 mb-4 mt-2 text-center text-[13px] font-bold leading-relaxed text-gray-500">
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
            className="fixed bottom-24 left-1/2 z-50 flex items-center gap-2 whitespace-nowrap rounded-full bg-gray-900 px-5 py-3 text-[13px] font-semibold text-white shadow-[0_12px_32px_rgba(15,23,42,0.24)]"
          >
            <span className="h-2 w-2 rounded-full bg-emerald-400" />
            {collectToast}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

/** Loading skeleton */
function HomePageSkeleton() {
  return (
    <div
      className="flex min-h-full flex-col animate-pulse bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      {/* TopBar */}
      <div className="px-5 pt-5">
        <div className="rounded-[28px] border border-white/70 bg-white/80 p-5">
          <div className="h-4 w-28 rounded-full bg-gray-200/80" />
          <div className="mt-3 h-6 w-44 rounded-lg bg-gray-200/80" />
          <div className="mt-2 h-4 w-56 rounded-lg bg-gray-100/90" />
        </div>
      </div>

      {/* Map placeholder */}
      <div className="mx-5 mt-3 h-[236px] rounded-[28px] border border-white/70 bg-white/80" />

      {/* Stat row */}
      <div className="mx-5 mt-3 grid grid-cols-3 gap-3">
        {[0, 1, 2].map((i) => (
          <div key={i} className="flex flex-col items-center gap-2 rounded-[22px] border border-white/70 bg-white/80 px-2 py-4">
            <div className="h-5 w-12 rounded bg-gray-200" />
            <div className="h-3 w-16 rounded bg-gray-100" />
          </div>
        ))}
      </div>

      {/* Card placeholder */}
      <div className="mx-5 mt-3 h-52 rounded-[28px] border border-white/70 bg-white/80" />
    </div>
  )
}
