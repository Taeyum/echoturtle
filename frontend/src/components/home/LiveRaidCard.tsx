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
    <div className="mx-4 mt-3 bg-mint-50 rounded-2xl p-4 border border-mint-200">
      {/* Header */}
      <div className="flex items-center justify-between mb-3">
        <div className="flex items-center gap-1.5">
          <span className="w-2 h-2 rounded-full bg-primary-500 animate-blink" />
          <span className="text-[11px] font-bold text-mint-600">LIVE</span>
        </div>
        <span className="text-[11px] font-semibold text-primary-500">
          {raid.endsAt ? getRemainingTime(raid.endsAt) + ' 남음' : ''}
        </span>
      </div>

      {/* Title */}
      <h3 className="text-[15px] font-extrabold text-mint-600 mb-0.5">
        {raid.title}
      </h3>
      <p className="text-[11px] font-semibold text-primary-500 mb-3">{raid.location}</p>

      {/* Stats */}
      <div className="grid grid-cols-3 gap-2 mb-3">
        {[
          { n: raid.collectedCount, l: '수거량' },
          { n: raid.participantCount, l: '참여자' },
          { n: raid.endsAt ? Math.max(0, Math.floor((new Date(raid.endsAt).getTime() - Date.now()) / 60000)) : 0, l: '남은 시간(분)' },
        ].map((s) => (
          <div key={s.l} className="bg-white rounded-xl py-2 px-1.5 text-center shadow-card">
            <p className="text-lg font-extrabold text-mint-600 leading-none">
              {formatCount(s.n)}
            </p>
            <p className="text-[9px] font-bold text-primary-500 mt-1">{s.l}</p>
          </div>
        ))}
      </div>

      {/* Progress */}
      <div className="h-1.5 bg-white/60 rounded-full overflow-hidden mb-1">
        <div
          className="h-full bg-primary-500 rounded-full transition-all duration-500"
          style={{ width: `${Math.min(progressRate, 100)}%` }}
        />
      </div>
      <div className="flex justify-between text-[10px] font-bold text-mint-600 mb-3">
        <span>{raid.participantCount}/{raid.targetCount}명</span>
        <span>{progressRate}% 달성</span>
      </div>

      {/* CTA */}
      <button
        onClick={() => navigate(ROUTES.RAID)}
        className="w-full py-3 rounded-xl bg-primary-500 text-white text-sm font-bold hover:bg-primary-600 active:bg-primary-700 transition-colors"
      >
        클린업 참여하기 &rarr;
      </button>
    </div>
  )
}
