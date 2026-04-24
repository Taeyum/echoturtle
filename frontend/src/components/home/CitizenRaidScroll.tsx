import { useNavigate } from 'react-router-dom'
import type { Raid } from '@/types'
import { buildRoute, ROUTES } from '@/constants/routes'

interface CitizenRaidScrollProps {
  raids: Raid[]
}

export default function CitizenRaidScroll({ raids }: CitizenRaidScrollProps) {
  const navigate = useNavigate()

  if (raids.length === 0) return null

  return (
    <div className="mt-6 mb-4">
      {/* Header */}
      <div className="flex items-center justify-between px-4 mb-2.5">
        <h2 className="text-sm font-bold text-gray-800">지금 시민들이 활동 중이에요</h2>
        <button
          onClick={() => navigate(ROUTES.RAID)}
          className="text-xs font-bold text-primary-500"
        >
          전체 보기 &rarr;
        </button>
      </div>

      {/* Hint */}
      <p className="px-4 text-[10px] font-semibold text-gray-400 mb-2">
        진행 중 {raids.length}개 &middot; 옆으로 밀어보세요
      </p>

      {/* Scroll area */}
      <div className="flex gap-3 overflow-x-auto px-4 pb-2 scrollbar-hide">
        {raids.map((raid) => {
          const progressRate = Math.round(
            (raid.participantCount / raid.targetCount) * 100,
          )
          return (
            <button
              key={raid.raidId}
              onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
              className="flex-shrink-0 w-[200px] bg-white rounded-2xl p-3.5 shadow-card border border-gray-100 text-left transition-shadow hover:shadow-card-hover"
            >
              {/* Badge */}
              <span className="inline-block px-2 py-0.5 rounded-full bg-primary-50 text-primary-600 text-[10px] font-bold mb-2">
                진행 중
              </span>

              {/* Title */}
              <p className="text-sm font-extrabold text-gray-900 truncate mb-0.5">
                {raid.title}
              </p>
              <p className="text-[10px] font-semibold text-gray-400 mb-0.5">
                {raid.location}
              </p>
              <p className="text-[10px] font-semibold text-gray-400 mb-3">
                by {raid.hostNickname ?? '시민'}
              </p>

              {/* Progress */}
              <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden mb-1">
                <div
                  className="h-full bg-primary-400 rounded-full"
                  style={{ width: `${Math.min(progressRate, 100)}%` }}
                />
              </div>
              <p className="text-[9px] font-bold text-gray-400">
                {raid.participantCount}/{raid.targetCount}명
              </p>
            </button>
          )
        })}
      </div>
    </div>
  )
}
