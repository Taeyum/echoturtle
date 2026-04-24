import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { Settings } from 'lucide-react'
import { turtleApi } from '@/api/turtle'
import { TURTLE_STAGES, BADGE_META, POINTS } from '@/constants/turtle'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import type { MyTurtle, TurtleStage } from '@/types'
import backgroundPng from '@/assets/background.png'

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

      <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-24 pt-5">
        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={0}
          className="relative overflow-hidden rounded-[30px] border border-white/45 bg-white/58 p-5 shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl"
        >
          <div className="absolute inset-0 bg-[linear-gradient(135deg,rgba(255,255,255,0.24),rgba(110,231,183,0.08),rgba(125,211,252,0.16))]" />
          <div className="relative flex items-start justify-between gap-3">
            <div className="min-w-0">
              <p className="text-[26px] font-black leading-[1.2] tracking-[-0.03em] text-slate-900">
                {turtle.name}
                <br />
                함께 성장 중
              </p>
              <p className="mt-2 whitespace-nowrap text-[12px] font-medium leading-relaxed text-slate-500 sm:text-[13px]">
                {turtle.stageName} 단계에서 다음 레벨을 향해 자라고 있어요.
              </p>
            </div>
            <button
              onClick={() => navigate(ROUTES.MY_INFO)}
              className="flex h-11 w-11 items-center justify-center rounded-full border border-white/50 bg-white/72 text-slate-500 shadow-[0_10px_24px_rgba(15,23,42,0.08)]"
            >
              <Settings size={17} />
            </button>
          </div>

          <div className="relative mt-5 flex items-center gap-4">
            <motion.div
              className="relative flex h-[120px] w-[120px] shrink-0 items-center justify-center rounded-full bg-white/55"
              animate={{ y: [0, -6, 0] }}
              transition={{ duration: 2.5, repeat: Infinity, ease: 'easeInOut' }}
            >
              <div className="absolute inset-0 rounded-full bg-white/55 blur-2xl" />
              <TurtleIcon size={88} className="relative drop-shadow-[0_18px_28px_rgba(15,118,110,0.18)]" />
            </motion.div>

            <div className="min-w-0 flex-1">
              <div className="mb-2 flex flex-wrap items-center gap-2">
                <span className="rounded-full bg-emerald-50 px-3 py-1 text-[11px] font-bold text-emerald-700">
                  Lv.{turtle.level}
                </span>
                <span className="whitespace-nowrap rounded-full bg-sky-50 px-3 py-1 text-[11px] font-bold text-sky-700">
                  {turtle.stageName}
                </span>
              </div>
              <div className="mb-1 h-[8px] overflow-hidden rounded-full bg-slate-200/70">
                <motion.div
                  className="h-full rounded-full bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500"
                  initial={{ width: 0 }}
                  animate={{ width: `${expPercent}%` }}
                  transition={{ duration: 1, ease: 'easeOut', delay: 0.3 }}
                />
              </div>
              <div className="flex justify-between text-[10px] font-bold text-slate-500">
                <span>
                  {turtle.currentExp.toLocaleString()} / {turtle.nextLevelExp.toLocaleString()} EXP
                </span>
                <span>다음까지 {(turtle.nextLevelExp - turtle.currentExp).toLocaleString()}</span>
              </div>
            </div>
          </div>

          <div className="relative mt-4 flex flex-wrap justify-center gap-1">
            {stages.map(([key, s], idx) => {
              const isCurrent = key === turtle.stage
              const isPast = s.minLevel < turtle.level
              const pastColors = [
                'bg-emerald-100 text-emerald-700',
                'bg-emerald-200 text-emerald-800',
                'bg-teal-500 text-white',
                'bg-slate-800 text-white',
              ]

              return (
                <div
                  key={key}
                  className={`rounded-full px-2 py-1 text-[9px] font-bold ${
                    isCurrent
                      ? 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white'
                      : isPast
                        ? pastColors[idx] ?? 'bg-emerald-100 text-emerald-700'
                        : 'bg-white/70 text-slate-400'
                  }`}
                >
                  Lv.{s.minLevel} {s.label}
                </div>
              )
            })}
          </div>
        </motion.section>

        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="mt-4 grid grid-cols-3 gap-2.5"
        >
          {[
            { value: turtle.totalPoints, label: '총 점수', color: 'text-emerald-600' },
            { value: turtle.uploadCount, label: '업로드 수', color: 'text-slate-900' },
            { value: turtle.raidCount, label: '클린업 참여', color: 'text-slate-900' },
          ].map((s) => (
            <div
              key={s.label}
              className="rounded-[24px] border border-white/45 bg-white/58 py-4 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
            >
              <p className={`text-[20px] font-extrabold leading-none ${s.color}`}>{s.value.toLocaleString()}</p>
              <p className="mt-1 text-[10px] font-semibold text-slate-400">{s.label}</p>
            </div>
          ))}
        </motion.section>

        <div className="mt-4 space-y-4">
          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="rounded-[28px] border border-white/45 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
            style={{
              background:
                'linear-gradient(145deg, rgba(16,185,129,0.84), rgba(20,184,166,0.78), rgba(56,189,248,0.7))',
            }}
          >
            <p className="mb-2 text-[11px] font-bold text-white/72">전체 랭킹</p>
            <div className="mb-1.5 flex items-end gap-1">
              <span className="text-[36px] font-extrabold leading-none text-white">{ranking.rank}</span>
              <span className="mb-1.5 text-[14px] font-bold text-white/80">위</span>
              <div className="ml-auto text-right">
                <p className="text-[22px] font-extrabold text-white">상위 {ranking.topPercent}%</p>
                <p className="text-[10px] font-semibold text-white/70">전체 {ranking.totalUsers.toLocaleString()}명 중</p>
              </div>
            </div>
            <div className="mb-1 h-[5px] overflow-hidden rounded-full bg-white/20">
              <div className="h-full rounded-full bg-white/85" style={{ width: `${100 - ranking.topPercent}%` }} />
            </div>
            <p className="text-[10px] font-semibold text-white/70">1위까지 {ranking.pointsToFirst.toLocaleString()}점 남았어요</p>
          </motion.section>

          <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={3}>
            <div className="mb-2 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-sky-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-sky-700 shadow-[0_8px_18px_rgba(56,189,248,0.08)]">
                내 주변 순위
              </h3>
            </div>
            <div className="overflow-hidden rounded-[26px] border border-white/45 bg-white/58 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
              {ranking.neighbors.map((n, idx) => (
                <div
                  key={n.userId}
                  className={`flex items-center gap-2.5 px-4 py-3 ${
                    n.isMe ? 'bg-emerald-50/75' : 'bg-transparent'
                  } ${idx > 0 ? 'border-t border-white/45' : ''}`}
                >
                  <span className={`w-6 text-center text-[12px] font-extrabold ${n.isMe ? 'text-emerald-700' : 'text-slate-400'}`}>
                    {n.rank}
                  </span>
                  {n.profileImageUrl ? (
                    <img src={n.profileImageUrl} alt={n.nickname} className="h-8 w-8 rounded-full object-cover" />
                  ) : (
                    <TurtleIcon size={28} />
                  )}
                  <div className="min-w-0 flex-1">
                    <p className={`truncate text-[12px] font-bold ${n.isMe ? 'text-emerald-700' : 'text-slate-800'}`}>
                      {n.nickname}
                      {n.isMe && ' (나)'}
                    </p>
                    <p className={`text-[10px] font-medium ${n.isMe ? 'text-emerald-600' : 'text-slate-400'}`}>
                      Lv.{n.level}
                      {n.isMe && ` · ${n.stageName}`}
                    </p>
                  </div>
                  <span className={`text-[13px] font-extrabold ${n.isMe ? 'text-emerald-700' : 'text-slate-500'}`}>
                    {n.totalPoints.toLocaleString()}점
                  </span>
                </div>
              ))}
            </div>
          </motion.section>

          <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={4}>
            <div className="mb-2 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)]">
                획득 배지
              </h3>
            </div>
            <div className="grid grid-cols-4 gap-3 rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
              {turtle.badges.map((b) => {
                const meta = BADGE_META[b.badgeType]
                return (
                  <div key={b.badgeId} className="flex flex-col items-center gap-1">
                    <div
                      className={`flex h-12 w-12 items-center justify-center rounded-full text-[20px] ${
                        b.earned
                          ? 'border-2 border-emerald-400 bg-emerald-50'
                          : 'border border-slate-200 bg-slate-100 opacity-40 grayscale'
                      }`}
                    >
                      {meta.emoji}
                    </div>
                    <span className="text-center text-[9px] font-bold text-slate-400">{meta.label}</span>
                  </div>
                )
              })}
            </div>
          </motion.section>

          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={5}
            className="rounded-[26px] border border-white/45 bg-white/58 px-4 py-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
          >
            <p className="mb-2 text-[12px] font-extrabold text-slate-900">포인트 획득 방법</p>
            <div className="flex flex-wrap gap-2">
              <span className="rounded-full bg-emerald-50 px-3 py-1.5 text-[11px] font-semibold text-emerald-700">
                사진 업로드 +{POINTS.UPLOAD}P
              </span>
              <span className="rounded-full bg-sky-50 px-3 py-1.5 text-[11px] font-semibold text-sky-700">
                QR 인증 +{POINTS.QR_VERIFY}P
              </span>
            </div>
          </motion.section>

          <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={6}>
            <div className="mb-2 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-slate-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-slate-700 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
                최근 활동
              </h3>
            </div>
            <div className="overflow-hidden rounded-[26px] border border-white/45 bg-white/58 px-4 py-2 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
              {activities.length > 0 ? (
                activities.map((a, i) => (
                  <div key={a.activityId} className={`flex items-center gap-3 py-3 ${i > 0 ? 'border-t border-white/45' : ''}`}>
                    <div className={`h-2 w-2 flex-shrink-0 rounded-full ${i < 2 ? 'bg-emerald-500' : 'bg-sky-300'}`} />
                    <span className="flex-1 text-[12px] font-semibold text-slate-700">{a.description}</span>
                    <span className="text-[12px] font-extrabold text-emerald-600">+{a.points}</span>
                    <span className="w-14 text-right text-[10px] font-medium text-slate-400">{formatTimeAgo(a.createdAt)}</span>
                  </div>
                ))
              ) : (
                <p className="py-8 text-center text-[12px] font-medium text-slate-300">아직 활동 기록이 없어요</p>
              )}
            </div>
          </motion.section>
        </div>
      </div>
    </div>
  )
}

function TurtleSkeleton() {
  return (
    <div
      className="flex min-h-full flex-col animate-pulse bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="px-4 pb-24 pt-5">
        <div className="h-[260px] rounded-[30px] bg-white/55" />
        <div className="mt-4 grid grid-cols-3 gap-2.5">
          {[0, 1, 2].map((i) => (
            <div key={i} className="h-20 rounded-[24px] bg-white/55" />
          ))}
        </div>
        <div className="mt-4 space-y-4">
          <div className="h-36 rounded-[28px] bg-white/55" />
          <div className="h-40 rounded-[28px] bg-white/55" />
        </div>
      </div>
    </div>
  )
}
