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
    <div className="mb-4 mt-6">
      <div className="mb-2.5 flex items-center justify-between px-5">
        <h2 className="text-[15px] font-extrabold tracking-[-0.02em] text-gray-950">에코 플로깅</h2>
        <button
          onClick={() => navigate(ROUTES.RAID)}
          className="text-xs font-extrabold text-gray-500"
        >
          전체 보기
        </button>
      </div>

      <p className="mb-2 px-5 text-[11px] font-bold text-gray-500">
        진행 중 {raids.length}개
      </p>

      <div className="scrollbar-hide flex gap-3 overflow-x-auto px-5 pb-2">
        {raids.map((raid) => {
          const progressRate = Math.round((raid.participantCount / raid.targetCount) * 100)
          return (
            <button
              key={raid.raidId}
              onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
              className="w-[204px] flex-shrink-0 rounded-[24px] border border-white/70 bg-white/84 p-4 text-left shadow-[0_12px_30px_rgba(15,118,110,0.07)] backdrop-blur-xl transition-all active:scale-[0.99]"
            >
              <span className="mb-2 inline-block rounded-full bg-primary-50 px-2.5 py-1 text-[10px] font-extrabold text-primary-700">
                진행 중
              </span>

              <p className="mb-1 truncate text-[15px] font-extrabold tracking-[-0.02em] text-gray-950">
                {raid.title}
              </p>
              <p className="mb-1 text-[11px] font-semibold text-gray-500">
                {raid.location}
              </p>
              <p className="mb-3 text-[11px] font-semibold text-gray-400">
                by {raid.hostNickname ?? '시민'}
              </p>

              <div className="mb-1.5 h-1.5 overflow-hidden rounded-full bg-gray-100">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-primary-500 to-ocean-500"
                  style={{ width: `${Math.min(progressRate, 100)}%` }}
                />
              </div>
              <p className="text-[10px] font-bold text-gray-500">
                {raid.participantCount}/{raid.targetCount}명
              </p>
            </button>
          )
        })}
      </div>
    </div>
  )
}
