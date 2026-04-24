import { useNavigate } from 'react-router-dom'
import type { Raid } from '@/types'
import { getDday, formatDateTime } from '@/utils/format'
import { buildRoute } from '@/constants/routes'

interface UpcomingRaidCardProps {
  raid: Raid
}

export default function UpcomingRaidCard({ raid }: UpcomingRaidCardProps) {
  const navigate = useNavigate()
  const progressRate = Math.round((raid.participantCount / raid.targetCount) * 100)
  const dday = getDday(raid.scheduledAt)

  return (
    <div className="mx-4 mt-4">
      <h2 className="text-sm font-bold text-gray-800 mb-2.5">다가오는 거북이 클린업</h2>

      <div className="bg-white rounded-2xl p-4 shadow-card border border-gray-100">
        {/* Badges */}
        <div className="flex items-center gap-2 mb-3">
          <span className="px-2.5 py-1 rounded-full bg-ocean-100 text-ocean-600 text-[11px] font-bold">
            {dday}
          </span>
          <span className="px-2.5 py-1 rounded-full bg-primary-50 text-primary-600 text-[11px] font-bold">
            예정
          </span>
        </div>

        {/* Info */}
        <h3 className="text-base font-extrabold text-gray-900 mb-1">
          {raid.title}
        </h3>
        <p className="text-xs font-semibold text-gray-400 mb-1">{raid.location}</p>
        <p className="text-xs font-semibold text-gray-400 mb-4">{formatDateTime(raid.scheduledAt)}</p>

        {/* Progress */}
        <div className="h-2 bg-gray-100 rounded-full overflow-hidden mb-1.5">
          <div
            className="h-full bg-gradient-to-r from-primary-400 to-primary-500 rounded-full transition-all duration-500"
            style={{ width: `${Math.min(progressRate, 100)}%` }}
          />
        </div>
        <p className="text-[10px] font-bold text-gray-400 mb-4">
          {raid.participantCount}/{raid.targetCount}명 ({progressRate}%)
        </p>

        {/* CTA */}
        <button
          onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
          className="w-full py-3 rounded-xl bg-primary-500 text-white text-sm font-bold hover:bg-primary-600 active:bg-primary-700 transition-colors"
        >
          참여 신청하기
        </button>
      </div>
    </div>
  )
}
