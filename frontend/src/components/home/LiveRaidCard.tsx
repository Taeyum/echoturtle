import { useNavigate } from 'react-router-dom'
import type { Raid } from '@/types'
import { formatCount } from '@/utils/format'
import { ROUTES } from '@/constants/routes'

interface LiveRaidCardProps {
  raid: Raid
}

function getRemainingTime(endsAt: string): string {
  const diff = new Date(endsAt).getTime() - Date.now()
  if (diff <= 0) return '종료'
  const h = Math.floor(diff / 3600000)
  const m = Math.floor((diff % 3600000) / 60000)
  return h > 0 ? `${h}시간 ${m}분` : `${m}분`
}

export default function LiveRaidCard({ raid }: LiveRaidCardProps) {
  const navigate = useNavigate()
  const progressRate = Math.round((raid.participantCount / raid.targetCount) * 100)

  return (
    <div className="mx-4 mt-3 rounded-[28px] border border-white/45 bg-white/55 p-4 backdrop-blur-xl shadow-[0_20px_48px_rgba(15,118,110,0.12)]">
      <div className="mb-3 flex items-center justify-between">
        <div className="flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-primary-500 animate-blink" />
          <span className="text-[11px] font-bold text-mint-700">LIVE</span>
        </div>
        <span className="text-[11px] font-semibold text-teal-600">
          {raid.endsAt ? `${getRemainingTime(raid.endsAt)} 남음` : ''}
        </span>
      </div>

      <h3 className="mb-0.5 text-[15px] font-extrabold text-slate-900">
        {raid.title}
      </h3>
      <p className="mb-3 text-[11px] font-semibold text-teal-600">{raid.location}</p>

      <div className="mb-3 grid grid-cols-3 gap-2">
        {[
          { n: raid.collectedCount, l: '수거량' },
          { n: raid.participantCount, l: '참여자' },
          {
            n: raid.endsAt
              ? Math.max(0, Math.floor((new Date(raid.endsAt).getTime() - Date.now()) / 60000))
              : 0,
            l: '남은 시간(분)',
          },
        ].map((s) => (
          <div
            key={s.l}
            className="rounded-[18px] border border-white/55 bg-white/72 px-1.5 py-2 text-center backdrop-blur-sm shadow-[0_10px_24px_rgba(15,23,42,0.08)]"
          >
            <p className="text-lg font-extrabold leading-none text-slate-900">
              {formatCount(s.n)}
            </p>
            <p className="mt-1 text-[9px] font-bold text-teal-600">{s.l}</p>
          </div>
        ))}
      </div>

      <div className="mb-1 h-1.5 overflow-hidden rounded-full bg-slate-200/70">
        <div
          className="h-full rounded-full bg-gradient-to-r from-emerald-400 via-teal-400 to-sky-400 transition-all duration-500"
          style={{ width: `${Math.min(progressRate, 100)}%` }}
        />
      </div>
      <div className="mb-3 flex justify-between text-[10px] font-bold text-slate-600">
        <span>{raid.participantCount}/{raid.targetCount}명</span>
        <span>{progressRate}% 달성</span>
      </div>

      <button
        onClick={() => navigate(ROUTES.RAID)}
        className="w-full rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3 text-sm font-bold text-white shadow-[0_14px_32px_rgba(16,185,129,0.28)] transition-all hover:brightness-105 active:scale-[0.99]"
      >
        클린업 참여하기 &rarr;
      </button>
    </div>
  )
}
