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
      <h2 className="mb-2.5 text-sm font-bold text-slate-800">다가오는 거북이 클린업</h2>

      <div className="rounded-[28px] border border-white/45 bg-white/55 p-4 backdrop-blur-xl shadow-[0_20px_48px_rgba(14,165,233,0.1)]">
        <div className="mb-3 flex items-center gap-2">
          <span className="rounded-full border border-sky-200/70 bg-sky-100/80 px-2.5 py-1 text-[11px] font-bold text-sky-700">
            {dday}
          </span>
          <span className="rounded-full border border-emerald-200/70 bg-emerald-50/85 px-2.5 py-1 text-[11px] font-bold text-emerald-700">
            예정
          </span>
        </div>

        <h3 className="mb-1 text-base font-extrabold text-slate-900">
          {raid.title}
        </h3>
        <p className="mb-1 text-xs font-semibold text-slate-500">{raid.location}</p>
        <p className="mb-4 text-xs font-semibold text-slate-500">{formatDateTime(raid.scheduledAt)}</p>

        <div className="mb-1.5 h-2 overflow-hidden rounded-full bg-slate-200/70">
          <div
            className="h-full rounded-full bg-gradient-to-r from-emerald-400 via-teal-400 to-sky-400 transition-all duration-500"
            style={{ width: `${Math.min(progressRate, 100)}%` }}
          />
        </div>
        <p className="mb-4 text-[10px] font-bold text-slate-500">
          {raid.participantCount}/{raid.targetCount}명 ({progressRate}%)
        </p>

        <button
          onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
          className="w-full rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3 text-sm font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)] transition-all hover:brightness-105 active:scale-[0.99]"
        >
          참여 신청하기
        </button>
      </div>
    </div>
  )
}
