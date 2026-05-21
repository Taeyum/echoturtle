import { useNavigate } from 'react-router-dom'
import type { Raid } from '@/types'
import { buildRoute } from '@/constants/routes'
import { formatDateTime } from '@/utils/format'
import { getStartCountdownLabel, isRaidDelayed } from '@/utils/raidTiming'

interface UpcomingRaidCardProps {
  raid: Raid
  isApplied?: boolean
}

export default function UpcomingRaidCard({ raid, isApplied = false }: UpcomingRaidCardProps) {
  const navigate = useNavigate()
  const progressRate = Math.round((raid.participantCount / raid.targetCount) * 100)
  const isDelayed = isRaidDelayed(raid)
  const countdown = getStartCountdownLabel(raid.scheduledAt)

  return (
    <div className="mx-5 mt-5">
      <h2 className="mb-2.5 px-1 text-[15px] font-extrabold tracking-[-0.02em] text-gray-950">다가오는 플로깅</h2>

      <div className="rounded-[28px] border border-white/70 bg-white/84 p-5 shadow-[0_16px_40px_rgba(14,165,233,0.09)] backdrop-blur-xl">
        <div className="mb-3 flex items-center gap-2">
          <span className="rounded-full bg-primary-50 px-2.5 py-1 text-[11px] font-extrabold text-primary-700">
            {isDelayed ? '지연됨' : `시작까지 ${countdown}`}
          </span>
          <span className="rounded-full bg-gray-100 px-2.5 py-1 text-[11px] font-extrabold text-gray-600">
            예정
          </span>
        </div>

        <h3 className="mb-1 text-[18px] font-extrabold tracking-[-0.03em] text-gray-950">{raid.title}</h3>
        <p className="mb-1 text-[13px] font-semibold text-gray-500">{raid.location}</p>
        <p className="mb-4 text-[12px] font-semibold text-gray-500">{formatDateTime(raid.scheduledAt)}</p>

        <div className="mb-1.5 h-2 overflow-hidden rounded-full bg-gray-100">
          <div
            className="h-full rounded-full bg-gradient-to-r from-primary-500 to-ocean-500 transition-all duration-500"
            style={{ width: `${Math.min(progressRate, 100)}%` }}
          />
        </div>
        <p className="mb-4 text-[11px] font-bold text-gray-500">
          {raid.participantCount}/{raid.targetCount}명 참여 중 ({progressRate}%)
        </p>

        <button
          onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
          disabled={isApplied}
          className={`w-full rounded-2xl py-3.5 text-sm font-extrabold transition-all active:scale-[0.99] ${
            isApplied
              ? 'bg-gray-100 text-gray-400'
              : 'bg-gradient-to-r from-primary-500 to-mint-500 text-white shadow-[0_12px_26px_rgba(34,197,94,0.22)]'
          }`}
        >
          {isApplied ? '참여 신청 완료' : '참여 신청하기'}
        </button>
      </div>
    </div>
  )
}
