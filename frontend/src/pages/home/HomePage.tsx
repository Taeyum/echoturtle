import { useState, useEffect } from 'react'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { homeApi } from '@/api/home'
import { formatCount } from '@/utils/format'
import { useTurtleSocket } from '@/hooks/useTurtleSocket'
import type { HomeStatus } from '@/types'
import MapSection from '@/components/home/MapSection'
import StatRow from '@/components/home/StatRow'
import LiveRaidCard from '@/components/home/LiveRaidCard'
import IdleSection from '@/components/home/IdleSection'
import UpcomingRaidCard from '@/components/home/UpcomingRaidCard'
import CitizenRaidScroll from '@/components/home/CitizenRaidScroll'

export default function HomePage() {
  const [devMode] = useState<'active' | 'idle'>('active')
  const [collectToast, setCollectToast] = useState<string | null>(null)

  const { data, isLoading } = useQuery<HomeStatus>({
    queryKey: ['home', 'status', devMode],
    queryFn: () => homeApi.getStatus(devMode).then((r) => r.data),
  })

  const isActive = data?.raid.isActive ?? false

  const { turtles, lastCollect } = useTurtleSocket({
    initialTurtles: data?.turtles ?? [],
    enabled: isActive,
  })

  // trash_collected 토스트
  useEffect(() => {
    if (!lastCollect) return
    setCollectToast(lastCollect.motivationMessage)
    const t = setTimeout(() => setCollectToast(null), 4000)
    return () => clearTimeout(t)
  }, [lastCollect])

  if (isLoading || !data) {
    return <HomePageSkeleton />
  }

  const { raid, summary, activeUserRaids } = data

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      {/* ===== Active State ===== */}
      {isActive && (
        <>
          <MapSection turtles={turtles} />

          <StatRow
            items={[
              { value: summary.collectedCount, label: '오늘 수거량', color: 'text-primary-600' },
              { value: summary.participantCount, label: '오늘 참여자', color: 'text-ocean-600' },
              { value: summary.uncollectedCount ?? 0, label: '미수거 신고', color: 'text-red-500' },
            ]}
          />

          {raid.currentRaid && <LiveRaidCard raid={raid.currentRaid} />}

          {/* Motivation */}
          <p className="text-center text-[13px] font-semibold text-gray-400 py-5 px-4 leading-relaxed border-t border-gray-100 mt-4">
            오늘 거북이가 바다거북 {formatCount(summary.collectedCount)}마리를 지켰어요
          </p>
        </>
      )}

      {/* ===== Idle State ===== */}
      {!isActive && (
        <>
          <IdleSection />

          <StatRow
            items={[
              { value: summary.collectedCount, label: '누적 수거량', color: 'text-primary-600' },
              { value: summary.participantCount, label: '누적 참여자', color: 'text-ocean-600' },
            ]}
          />

          {raid.upcomingRaid && <UpcomingRaidCard raid={raid.upcomingRaid} />}

          <CitizenRaidScroll raids={activeUserRaids} />

          {/* Motivation */}
          <p className="text-center text-[13px] font-semibold text-gray-400 py-5 px-4 leading-relaxed border-t border-gray-100 mt-2">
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
    <div className="flex flex-col min-h-full bg-gray-50 animate-pulse">
      {/* TopBar */}
      <div className="h-14 bg-white border-b border-gray-100 px-4 flex items-center">
        <div className="w-32 h-5 bg-gray-200 rounded-lg" />
      </div>

      {/* Map placeholder */}
      <div className="h-[220px] bg-gray-100" />

      {/* Stat row */}
      <div className="grid grid-cols-3 gap-[1px] bg-gray-100">
        {[0, 1, 2].map((i) => (
          <div key={i} className="bg-white py-4 flex flex-col items-center gap-2">
            <div className="w-12 h-5 bg-gray-200 rounded" />
            <div className="w-16 h-3 bg-gray-100 rounded" />
          </div>
        ))}
      </div>

      {/* Card placeholder */}
      <div className="mx-4 mt-3 h-52 bg-gray-100 rounded-2xl" />
    </div>
  )
}
