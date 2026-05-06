import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { Settings } from 'lucide-react'
import { turtleApi } from '@/api/turtle'
import { toCumulativeRanking, toMyTurtle, toTurtleActivities, toTurtleBadges } from '@/api/mappers/turtleMapper'
import { POINTS, TURTLE_STAGES } from '@/constants/turtle'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import type { CumulativeRanking, TurtleActivity, TurtleBadge, TurtleStage } from '@/types/turtle'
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
  const mins = Math.max(0, Math.floor(diff / 60000))
  if (mins < 60) return `${mins}분 전`
  const hours = Math.floor(mins / 60)
  if (hours < 24) return `${hours}시간 전`
  const days = Math.floor(hours / 24)
  return `${days}일 전`
}

function badgeFallbackLabel(code: string) {
  return code.slice(0, 1).toUpperCase()
}

function badgeCategoryLabel(iconUrl: string | null) {
  if (!iconUrl) return 'Other'
  if (iconUrl.includes('/action/')) return 'Action'
  if (iconUrl.includes('/consistency/')) return 'Consistency'
  if (iconUrl.includes('/contribution/')) return 'Contribution'
  if (iconUrl.includes('/host/')) return 'Host'
  return 'Other'
}

function rankingAvatarLabel(nickname: string) {
  return nickname.trim().slice(0, 1).toUpperCase() || '?'
}

function RankingAvatar({ nickname, profileImageUrl }: { nickname: string; profileImageUrl: string | null }) {
  if (profileImageUrl) {
    return (
      <img
        src={profileImageUrl}
        alt={`${nickname} 프로필`}
        className="h-9 w-9 rounded-full object-cover ring-1 ring-slate-200/80"
      />
    )
  }

  return (
    <div className="flex h-9 w-9 items-center justify-center rounded-full bg-slate-200 text-[11px] font-extrabold text-slate-600">
      {rankingAvatarLabel(nickname)}
    </div>
  )
}

export default function MyTurtlePage() {
  const navigate = useNavigate()

  const turtleQuery = useQuery({
    queryKey: ['turtles', 'me'],
    queryFn: () => turtleApi.getMyTurtle().then((r) => toMyTurtle(r.data)),
  })

  const activitiesQuery = useQuery({
    queryKey: ['turtles', 'me', 'activities'],
    queryFn: () => turtleApi.getActivities({ limit: 10 }).then((r) => toTurtleActivities(r.data)),
  })

  const badgesQuery = useQuery({
    queryKey: ['turtles', 'me', 'badges'],
    queryFn: () => turtleApi.getBadges().then((r) => toTurtleBadges(r.data)),
  })

  const rankingQuery = useQuery({
    queryKey: ['rankings', 'cumulative'],
    queryFn: () => turtleApi.getCumulativeRanking({ size: 5 }).then((r) => toCumulativeRanking(r.data)),
  })

  if (turtleQuery.isLoading) return <TurtleSkeleton />

  if (turtleQuery.isError) {
    return <TurtleMessage message="내 거북이 정보를 불러오지 못했어요." />
  }

  const turtle = turtleQuery.data
  if (!turtle) {
    return <TurtleMessage message="내 거북이 정보가 아직 없어요." />
  }

  const activities = activitiesQuery.data ?? []
  const badges = badgesQuery.data ?? []
  const expPercent = turtle.nextLevelExp > 0
    ? Math.min((turtle.currentExp / turtle.nextLevelExp) * 100, 100)
    : 0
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
              <p className="text-[26px] font-black leading-[1.2] text-slate-900">
                내 거북이
                <br />
                바다를 향해 성장 중
              </p>
              <p className="mt-2 text-[12px] font-medium leading-relaxed text-slate-500 sm:text-[13px]">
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
              <TurtleIcon level={turtle.level} size={88} className="relative drop-shadow-[0_18px_28px_rgba(15,118,110,0.18)]" />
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
            {stages.map(([key, stageInfo], idx) => {
              const isCurrent = key === turtle.stage
              const isPast = stageInfo.minLevel < turtle.level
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
                  Lv.{stageInfo.minLevel} {stageInfo.label}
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
          className="mt-4 grid grid-cols-2 gap-2.5"
        >
          {[
            { value: turtle.totalPoints, label: '총 점수', color: 'text-emerald-600' },
            { value: turtle.totalPickups, label: '누적 수거', color: 'text-slate-900' },
          ].map((stat) => (
            <div
              key={stat.label}
              className="rounded-[24px] border border-white/45 bg-white/58 py-4 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
            >
              <p className={`text-[20px] font-extrabold leading-none ${stat.color}`}>{stat.value.toLocaleString()}</p>
              <p className="mt-1 text-[10px] font-semibold text-slate-400">{stat.label}</p>
            </div>
          ))}
        </motion.section>

        <div className="mt-4 space-y-4">
          <RankingSection
            ranking={rankingQuery.data ?? null}
            turtleUserId={turtle.turtleId}
            isLoading={rankingQuery.isLoading}
            isError={rankingQuery.isError}
          />

          <BadgeSection badges={badges} isLoading={badgesQuery.isLoading} isError={badgesQuery.isError} />

          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={3}
            className="rounded-[26px] border border-white/45 bg-white/58 px-4 py-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg"
          >
            <p className="mb-2 text-[12px] font-extrabold text-slate-900">포인트 획득 방법</p>
            <div className="flex flex-wrap gap-2">
              <span className="rounded-full bg-emerald-50 px-3 py-1.5 text-[11px] font-semibold text-emerald-700">
                참여 신청 +{POINTS.APPLY}P
              </span>
              <span className="rounded-full bg-sky-50 px-3 py-1.5 text-[11px] font-semibold text-sky-700">
                QR 인증 +{POINTS.QR_VERIFY}P
              </span>
              <span className="rounded-full bg-amber-50 px-3 py-1.5 text-[11px] font-semibold text-amber-700">
                시민 클린업 주최 보너스 ({POINTS.HOST_BONUS_MIN_VERIFIED}명 이상 인증 시 {POINTS.HOST_BONUS_BASE}P + 인증 인원 수)
              </span>
            </div>
          </motion.section>

          <ActivitySection
            activities={activities}
            isLoading={activitiesQuery.isLoading}
            isError={activitiesQuery.isError}
          />
        </div>
      </div>
    </div>
  )
}

function RankingSection({
  ranking,
  turtleUserId,
  isLoading,
  isError,
}: {
  ranking: CumulativeRanking | null
  turtleUserId: string
  isLoading: boolean
  isError: boolean
}) {
  const topRankings = ranking?.entries ?? []
  const myRanking = ranking?.myEntry ?? topRankings.find((entry) => entry.userId === turtleUserId) ?? null

  return (
    <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={2}>
      <div className="mb-2 flex items-center justify-between px-1">
        <h3 className="inline-flex items-center rounded-full border border-amber-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-amber-700 shadow-[0_8px_18px_rgba(245,158,11,0.08)]">
          누적 랭킹
        </h3>
        <span className="text-[11px] font-bold text-slate-500">매일 00시에 갱신돼요</span>
      </div>
      <div className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
        {isLoading && <p className="py-6 text-center text-[12px] font-medium text-slate-300">랭킹을 불러오는 중이에요.</p>}
        {isError && <p className="py-6 text-center text-[12px] font-medium text-red-400">랭킹을 불러오지 못했어요.</p>}
        {!isLoading && !isError && topRankings.length === 0 && (
          <p className="py-6 text-center text-[12px] font-medium text-slate-300">집계된 랭킹이 아직 없어요.</p>
        )}
        {!isLoading && !isError && topRankings.length > 0 && (
          <div className="space-y-3">
            {topRankings.map((entry) => {
              const isMe = entry.userId === turtleUserId

              return (
                <div
                  key={entry.userId}
                  className={`flex items-center justify-between rounded-[20px] px-3.5 py-3 ${
                    isMe ? 'bg-emerald-50/90 ring-1 ring-emerald-200/70' : 'bg-white/72'
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <div className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-900 text-[11px] font-extrabold text-white">
                      {entry.rank}
                    </div>
                    <RankingAvatar nickname={entry.nickname} profileImageUrl={entry.profileImageUrl} />
                    <div>
                      <p className="text-[13px] font-bold text-slate-800">
                        {entry.nickname}
                        {isMe ? ' · 나' : ''}
                      </p>
                      <p className="text-[10px] font-semibold text-slate-400">누적 포인트</p>
                    </div>
                  </div>
                  <span className="text-[13px] font-extrabold text-emerald-600">{entry.points.toLocaleString()}P</span>
                </div>
              )
            })}
          </div>
        )}
      </div>
      {!isLoading && !isError && myRanking && (
        <div className="mt-3 rounded-[24px] border border-emerald-200/70 bg-gradient-to-r from-emerald-500 to-teal-500 px-4 py-3 text-white shadow-[0_18px_40px_rgba(16,185,129,0.18)]">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <div className="flex h-8 w-8 items-center justify-center rounded-full bg-white/20 text-[11px] font-extrabold text-white">
                {myRanking.rank}
              </div>
              <RankingAvatar nickname={myRanking.nickname} profileImageUrl={myRanking.profileImageUrl} />
              <div>
                <p className="text-[11px] font-semibold text-white/80">내 순위</p>
                <p className="mt-1 text-[17px] font-extrabold">
                  {myRanking.nickname} · 나
                </p>
              </div>
            </div>
            <div className="text-right">
              <p className="text-[11px] font-semibold text-white/80">누적 포인트</p>
              <p className="mt-1 text-[17px] font-extrabold">{myRanking.points.toLocaleString()}P</p>
            </div>
          </div>
        </div>
      )}
    </motion.section>
  )
}

function BadgeSection({
  badges,
  isLoading,
  isError,
}: {
  badges: TurtleBadge[]
  isLoading: boolean
  isError: boolean
}) {
  const [selectedBadgeId, setSelectedBadgeId] = useState<string | null>(null)
  const groupedBadges = badges.reduce<Record<string, TurtleBadge[]>>((acc, badge) => {
    const category = badgeCategoryLabel(badge.iconUrl)
    acc[category] ??= []
    acc[category].push(badge)
    return acc
  }, {})
  const orderedCategories = ['Action', 'Consistency', 'Contribution', 'Host', 'Other']
    .filter((category) => groupedBadges[category]?.length)

  return (
    <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={2}>
      <div className="mb-2 flex items-center justify-between px-1">
        <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)]">
          획득 뱃지
        </h3>
      </div>
      <div className="overflow-visible rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
        {isLoading && <p className="py-6 text-center text-[12px] font-medium text-slate-300">뱃지를 불러오는 중이에요.</p>}
        {isError && <p className="py-6 text-center text-[12px] font-medium text-red-400">뱃지를 불러오지 못했어요.</p>}
        {!isLoading && !isError && badges.length === 0 && (
          <p className="py-6 text-center text-[12px] font-medium text-slate-300">아직 표시할 뱃지가 없어요.</p>
        )}
        {!isLoading && !isError && orderedCategories.map((category) => (
          <div key={category} className="mt-3 first:mt-0">
            <p className="mb-2 px-1 text-[11px] font-extrabold uppercase tracking-[0.08em] text-slate-400">{category}</p>
            <div className="grid grid-cols-3 gap-2.5">
              {groupedBadges[category].map((badge) => {
                const isSelected = selectedBadgeId === badge.badgeId

                return (
                  <button
                    key={badge.badgeId}
                    type="button"
                    onClick={() => setSelectedBadgeId(isSelected ? null : badge.badgeId)}
                    className={`relative overflow-visible rounded-[20px] bg-white/72 px-2 py-3 text-center transition ${
                      badge.earned ? '' : 'opacity-45 grayscale'
                    } ${isSelected ? 'ring-2 ring-emerald-200/80 bg-emerald-50/70' : ''}`}
                  >
                    {isSelected && (
                      <div className="absolute -right-2 -top-2 z-20 max-w-[140px] rounded-[14px] bg-slate-900 px-3 py-2 text-left shadow-[0_14px_28px_rgba(15,23,42,0.24)]">
                        <p className="text-[10px] font-medium leading-relaxed text-white">{badge.description}</p>
                        <div className="absolute -bottom-1.5 right-4 h-3 w-3 rotate-45 bg-slate-900" />
                      </div>
                    )}
                    <div className="mx-auto flex h-14 w-14 items-center justify-center overflow-hidden rounded-full border border-emerald-100 bg-emerald-50 text-[16px] font-extrabold text-emerald-700">
                      {badge.iconUrl ? (
                        <img src={badge.iconUrl} alt="" className="h-full w-full object-cover" />
                      ) : (
                        badgeFallbackLabel(badge.code)
                      )}
                    </div>
                    <p className="mt-2 line-clamp-2 text-[11px] font-extrabold leading-tight text-slate-800">{badge.title}</p>
                  </button>
                )
              })}
            </div>
          </div>
        ))}
      </div>
    </motion.section>
  )
}

function ActivitySection({
  activities,
  isLoading,
  isError,
}: {
  activities: TurtleActivity[]
  isLoading: boolean
  isError: boolean
}) {
  return (
    <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={4}>
      <div className="mb-2 flex items-center justify-between px-1">
        <h3 className="inline-flex items-center rounded-full border border-slate-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-slate-700 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
          최근 활동
        </h3>
      </div>
      <div className="overflow-hidden rounded-[26px] border border-white/45 bg-white/58 px-4 py-2 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
        {isLoading && <p className="py-8 text-center text-[12px] font-medium text-slate-300">활동 기록을 불러오는 중이에요.</p>}
        {isError && <p className="py-8 text-center text-[12px] font-medium text-red-400">활동 기록을 불러오지 못했어요.</p>}
        {!isLoading && !isError && activities.length > 0 ? (
          activities.map((activity, index) => (
            <div key={activity.activityId} className={`flex items-center gap-3 py-3 ${index > 0 ? 'border-t border-white/45' : ''}`}>
              <div className={`h-2 w-2 flex-shrink-0 rounded-full ${index < 2 ? 'bg-emerald-500' : 'bg-sky-300'}`} />
              <span className="flex-1 text-[12px] font-semibold text-slate-700">{activity.description}</span>
              <span className="text-[12px] font-extrabold text-emerald-600">+{activity.points}</span>
              <span className="w-14 text-right text-[10px] font-medium text-slate-400">{formatTimeAgo(activity.createdAt)}</span>
            </div>
          ))
        ) : null}
        {!isLoading && !isError && activities.length === 0 && (
          <p className="py-8 text-center text-[12px] font-medium text-slate-300">아직 활동 기록이 없어요.</p>
        )}
      </div>
    </motion.section>
  )
}

function TurtleMessage({ message }: { message: string }) {
  return (
    <div
      className="flex min-h-full flex-col items-center justify-center gap-3 bg-[#eef9f5] px-6 text-center"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <TurtleIcon size={64} />
      <p className="text-[14px] font-bold text-slate-600">{message}</p>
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
        <div className="mt-4 grid grid-cols-2 gap-2.5">
          {[0, 1].map((item) => (
            <div key={item} className="h-20 rounded-[24px] bg-white/55" />
          ))}
        </div>
        <div className="mt-4 space-y-4">
          <div className="h-40 rounded-[28px] bg-white/55" />
          <div className="h-36 rounded-[28px] bg-white/55" />
        </div>
      </div>
    </div>
  )
}
