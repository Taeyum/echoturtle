import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { Settings } from 'lucide-react'
import { turtleApi } from '@/api/turtle'
import { TURTLE_STAGES, BADGE_META, POINTS } from '@/constants/turtle'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import type { MyTurtle, TurtleStage } from '@/types'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.5, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

function formatTimeAgo(dateStr: string) {
  const diff = Date.now() - new Date(dateStr).getTime()
  const mins = Math.floor(diff / 60000)
  if (mins < 60) return `${mins}분 전`
  const hours = Math.floor(mins / 60)
  if (hours < 24) return `${hours}시간 전`
  const days = Math.floor(hours / 24)
  return `${days}일 전`
}

export default function MyTurtlePage() {
  const navigate = useNavigate()

  const { data: turtle, isLoading } = useQuery<MyTurtle>({
    queryKey: ['my-turtle'],
    queryFn: () => turtleApi.getMyTurtle().then((r) => r.data),
  })

  const { data: activitiesData } = useQuery({
    queryKey: ['my-turtle', 'activities'],
    queryFn: () => turtleApi.getActivities({ page: 1, size: 10 }).then((r) => r.data),
  })

  if (isLoading || !turtle) return <TurtleSkeleton />

  const activities = activitiesData?.items ?? []
  const { ranking } = turtle
  const expPercent = Math.min((turtle.currentExp / turtle.nextLevelExp) * 100, 100)
  const stages = Object.entries(TURTLE_STAGES) as [TurtleStage, { label: string; emoji: string; minLevel: number }][]

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      {/* Header */}
      <header className="flex items-center justify-between h-14 px-4 bg-white border-b border-gray-100">
        <h1 className="text-[16px] font-extrabold text-gray-900">내 거북이</h1>
        <div className="flex items-center gap-2">
          <span className="text-[10px] font-semibold text-gray-400">{turtle.stageName} {turtle.name}</span>
          <button
            onClick={() => navigate(ROUTES.MY_INFO)}
            className="w-8 h-8 rounded-full bg-gray-50 border border-gray-100 flex items-center justify-center"
          >
            <Settings size={15} className="text-gray-500" />
          </button>
        </div>
      </header>

      {/* Hero — 초록 배경 */}
      <motion.div
        variants={fadeUp} initial="hidden" animate="visible" custom={0}
        className="bg-mint-50 px-5 py-6 text-center"
      >
        <motion.div
          className="text-[60px] leading-none mb-2"
          animate={{ y: [0, -6, 0] }}
          transition={{ duration: 2.5, repeat: Infinity, ease: 'easeInOut' }}
        >
          <TurtleIcon size={60} className="mx-auto" />
        </motion.div>
        <h2 className="text-[16px] font-extrabold text-turtle-eye">{turtle.name}</h2>
        <p className="text-[11px] font-bold text-primary-600 mt-0.5 mb-3">
          Lv.{turtle.level} · {turtle.stageName}
        </p>

        {/* EXP bar */}
        <div className="h-[7px] bg-mint-200 rounded-full overflow-hidden mb-1">
          <motion.div
            className="h-full rounded-full bg-turtle-eye"
            initial={{ width: 0 }}
            animate={{ width: `${expPercent}%` }}
            transition={{ duration: 1, ease: 'easeOut', delay: 0.3 }}
          />
        </div>
        <div className="flex justify-between text-[10px] font-bold text-turtle-eye mb-3">
          <span>{turtle.currentExp.toLocaleString()} / {turtle.nextLevelExp.toLocaleString()} EXP</span>
          <span>Lv.{turtle.level + 1}까지 {(turtle.nextLevelExp - turtle.currentExp).toLocaleString()}</span>
        </div>

        {/* Stage pills */}
        <div className="flex gap-1.5 justify-center flex-wrap">
          {stages.map(([key, s], idx) => {
            const isCurrent = key === turtle.stage
            const isPast = s.minLevel < turtle.level

            // 낮은 레벨 = 연한 초록, 높은 레벨 = 진한 초록
            const pastColors = [
              'bg-primary-100 text-primary-500', // Lv.1 알 — 연한 초록
              'bg-primary-200 text-primary-700', // Lv.2 새끼 — 중간 초록
              'bg-primary-400 text-white',       // Lv.3 수호자 — 진한 초록
              'bg-gray-800 text-white',          // Lv.7 전설 — 어두운색
            ]

            return (
              <div
                key={key}
                className={`px-2.5 py-1 rounded-full text-[10px] font-bold ${
                  isCurrent
                    ? 'bg-primary-600 text-white'
                    : isPast
                      ? pastColors[idx] ?? 'bg-mint-200 text-mint-600'
                      : 'bg-gray-100 text-gray-400'
                }`}
              >
                Lv.{s.minLevel} {s.label}
              </div>
            )
          })}
        </div>
      </motion.div>

      {/* Score row */}
      <motion.div
        variants={fadeUp} initial="hidden" animate="visible" custom={1}
        className="grid grid-cols-3 border-b border-gray-100"
      >
        {[
          { value: turtle.totalPoints, label: '총 점수', color: 'text-primary-600' },
          { value: turtle.uploadCount, label: '업로드 수', color: 'text-gray-900' },
          { value: turtle.raidCount, label: '레이드 참여', color: 'text-gray-900' },
        ].map((s, i) => (
          <div key={s.label} className={`bg-white py-3 text-center ${i > 0 ? 'border-l border-gray-100' : ''}`}>
            <p className={`text-[20px] font-extrabold leading-none ${s.color}`}>{s.value.toLocaleString()}</p>
            <p className="text-[10px] font-semibold text-gray-400 mt-1">{s.label}</p>
          </div>
        ))}
      </motion.div>

      <div className="px-4 py-4 space-y-4 pb-24">
        {/* Ranking card — 그라데이션 */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={2}
          className="rounded-2xl p-4 pb-3"
          style={{ background: 'linear-gradient(135deg, #0F6E56, #1D9E75)' }}
        >
          <p className="text-[11px] font-bold text-white/70 mb-2">🏆 전체 랭킹</p>
          <div className="flex items-end gap-1 mb-1.5">
            <span className="text-[36px] font-extrabold text-white leading-none">{ranking.rank}</span>
            <span className="text-[14px] font-bold text-white/80 mb-1.5">위</span>
            <div className="ml-auto text-right">
              <p className="text-[22px] font-extrabold text-mint-200">상위 {ranking.topPercent}%</p>
              <p className="text-[10px] font-semibold text-white/60">전체 {ranking.totalUsers.toLocaleString()}명 중</p>
            </div>
          </div>
          <div className="h-[5px] bg-white/20 rounded-full overflow-hidden mb-1">
            <div
              className="h-full rounded-full bg-mint-200"
              style={{ width: `${100 - ranking.topPercent}%` }}
            />
          </div>
          <p className="text-[10px] font-semibold text-white/60">
            1위까지 {ranking.pointsToFirst.toLocaleString()}점 남았어요
          </p>
        </motion.div>

        {/* Neighbors */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={3}>
          <h3 className="text-[14px] font-extrabold text-gray-900 mb-2 px-1">내 주변 순위</h3>
          <div className="rounded-xl overflow-hidden border border-gray-100">
            {ranking.neighbors.map((n, idx) => (
              <div
                key={n.userId}
                className={`flex items-center gap-2.5 px-3.5 py-2.5 ${
                  n.isMe ? 'bg-mint-50' : 'bg-gray-50'
                } ${idx > 0 ? 'border-t border-gray-100' : ''}`}
              >
                <span className={`w-6 text-center text-[12px] font-extrabold ${n.isMe ? 'text-turtle-eye' : 'text-gray-400'}`}>
                  {n.rank}
                </span>
                {n.profileImageUrl ? (
                  <img src={n.profileImageUrl} alt={n.nickname} className="w-7 h-7 rounded-full object-cover" />
                ) : (
                  <TurtleIcon size={24} />
                )}
                <div className="flex-1 min-w-0">
                  <p className={`text-[12px] font-bold truncate ${n.isMe ? 'text-turtle-eye' : 'text-gray-800'}`}>
                    {n.nickname}{n.isMe && ' (나)'}
                  </p>
                  <p className={`text-[10px] font-medium ${n.isMe ? 'text-primary-500' : 'text-gray-400'}`}>
                    Lv.{n.level}{n.isMe && ` · ${n.stageName}`}
                  </p>
                </div>
                <span className={`text-[13px] font-extrabold ${n.isMe ? 'text-turtle-eye' : 'text-gray-500'}`}>
                  {n.totalPoints.toLocaleString()}점
                </span>
              </div>
            ))}
          </div>
        </motion.div>

        {/* Badges */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={4}>
          <h3 className="text-[14px] font-extrabold text-gray-900 mb-2 px-1">획득 뱃지</h3>
          <div className="grid grid-cols-4 gap-3">
            {turtle.badges.map((b) => {
              const meta = BADGE_META[b.badgeType]
              return (
                <div key={b.badgeId} className="flex flex-col items-center gap-1">
                  <div
                    className={`w-11 h-11 rounded-full flex items-center justify-center text-[20px] ${
                      b.earned
                        ? 'bg-mint-50 border-2 border-primary-500'
                        : 'bg-gray-100 border-[1.5px] border-gray-200 opacity-40 grayscale'
                    }`}
                  >
                    {meta.emoji}
                  </div>
                  <span className="text-[9px] font-bold text-gray-400 text-center">{meta.label}</span>
                </div>
              )
            })}
          </div>
        </motion.div>

        {/* Point info */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={5}
          className="bg-mint-50 rounded-2xl px-4 py-3"
        >
          <p className="text-[11px] font-extrabold text-turtle-eye mb-1.5">포인트 획득 방법</p>
          <div className="flex gap-4">
            <span className="text-[11px] font-semibold text-primary-600">📸 사진 업로드 +{POINTS.UPLOAD}P</span>
            <span className="text-[11px] font-semibold text-primary-600">✅ QR 인증 +{POINTS.QR_VERIFY}P</span>
          </div>
        </motion.div>

        {/* Recent activity */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={6}>
          <h3 className="text-[14px] font-extrabold text-gray-900 mb-2 px-1">최근 활동</h3>
          {activities.length > 0 ? (
            <div>
              {activities.map((a, i) => (
                <div
                  key={a.activityId}
                  className={`flex items-center gap-3 py-2.5 ${i > 0 ? 'border-t border-gray-100' : ''}`}
                >
                  <div className={`w-2 h-2 rounded-full flex-shrink-0 ${
                    i < 2 ? 'bg-primary-500' : 'bg-mint-300'
                  }`} />
                  <span className="flex-1 text-[12px] font-semibold text-gray-700">{a.description}</span>
                  <span className="text-[12px] font-extrabold text-primary-600">+{a.points}</span>
                  <span className="text-[10px] font-medium text-gray-400 w-14 text-right">{formatTimeAgo(a.createdAt)}</span>
                </div>
              ))}
            </div>
          ) : (
            <p className="text-[12px] font-medium text-gray-300 text-center py-6">아직 활동 기록이 없어요</p>
          )}
        </motion.div>
      </div>
    </div>
  )
}

function TurtleSkeleton() {
  return (
    <div className="flex flex-col min-h-full bg-gray-50 animate-pulse">
      <div className="h-14 bg-white border-b border-gray-100 px-4 flex items-center">
        <div className="w-24 h-5 bg-gray-200 rounded-lg" />
      </div>
      <div className="bg-mint-50 h-52" />
      <div className="grid grid-cols-3 h-16 border-b border-gray-100">
        {[0, 1, 2].map((i) => <div key={i} className="bg-white" />)}
      </div>
      <div className="px-4 py-4 space-y-4">
        <div className="h-40 bg-gray-100 rounded-2xl" />
        <div className="h-36 bg-gray-100 rounded-xl" />
      </div>
    </div>
  )
}

