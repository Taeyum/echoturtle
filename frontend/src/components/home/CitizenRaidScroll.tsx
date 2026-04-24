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
      <div className="mb-2.5 flex items-center justify-between px-4">
        <h2 className="text-sm font-bold text-slate-800">지금 시민들이 활동 중이에요</h2>
        <button
          onClick={() => navigate(ROUTES.RAID)}
          className="text-xs font-bold text-teal-600"
        >
          전체 보기 &rarr;
        </button>
      </div>

      <p className="mb-2 px-4 text-[10px] font-semibold text-slate-500">
        진행 중 {raids.length}개 &middot; 옆으로 밀어보세요
      </p>

      <div className="scrollbar-hide flex gap-3 overflow-x-auto px-4 pb-2">
        {raids.map((raid) => {
          const progressRate = Math.round((raid.participantCount / raid.targetCount) * 100)
          return (
            <button
              key={raid.raidId}
              onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
              className="w-[200px] flex-shrink-0 rounded-[24px] border border-white/45 bg-white/58 p-3.5 text-left backdrop-blur-lg shadow-[0_18px_40px_rgba(15,23,42,0.08)] transition-all hover:-translate-y-0.5 hover:shadow-[0_20px_42px_rgba(15,23,42,0.1)]"
            >
              <span className="mb-2 inline-block rounded-full border border-emerald-200/70 bg-emerald-50/85 px-2 py-0.5 text-[10px] font-bold text-emerald-700">
                진행 중
              </span>

              <p className="mb-0.5 truncate text-sm font-extrabold text-slate-900">
                {raid.title}
              </p>
              <p className="mb-0.5 text-[10px] font-semibold text-slate-500">
                {raid.location}
              </p>
              <p className="mb-3 text-[10px] font-semibold text-slate-500">
                by {raid.hostNickname ?? '시민'}
              </p>

              <div className="mb-1 h-1.5 overflow-hidden rounded-full bg-slate-200/70">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-emerald-400 via-teal-400 to-sky-400"
                  style={{ width: `${Math.min(progressRate, 100)}%` }}
                />
              </div>
              <p className="text-[9px] font-bold text-slate-500">
                {raid.participantCount}/{raid.targetCount}명
              </p>
            </button>
          )
        })}
      </div>
    </div>
  )
}
