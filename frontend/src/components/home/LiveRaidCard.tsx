import { useNavigate } from 'react-router-dom'
import { MapPin } from 'lucide-react'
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
    <div className="mx-5 mt-3 rounded-[28px] border border-white/70 bg-white/84 p-5 shadow-[0_16px_40px_rgba(15,118,110,0.10)] backdrop-blur-xl">
      <div className="mb-4 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className="h-2 w-2 rounded-full bg-emerald-500 animate-blink" />
          <span className="text-[12px] font-extrabold text-emerald-600">진행 중</span>
        </div>
        <span className="text-[12px] font-bold text-gray-500">
          {raid.endsAt ? `${getRemainingTime(raid.endsAt)} 남음` : ''}
        </span>
      </div>

      <div className="mb-4 flex items-baseline justify-between gap-3">
        <h3 className="min-w-0 flex-1 truncate text-[18px] font-extrabold tracking-[-0.03em] text-gray-950">
          {raid.title}
        </h3>
        <p className="flex max-w-[42%] items-center justify-end gap-1 truncate text-right text-[13px] font-bold text-gray-500">
          <MapPin size={13} className="shrink-0 text-emerald-500" />
          <span className="truncate">{raid.location}</span>
        </p>
      </div>

      <div className="mb-4 grid grid-cols-3 gap-2.5">
        {[
          { n: raid.collectedCount, l: '수거량', unit: '' },
          { n: raid.participantCount, l: '참여자', unit: '' },
          {
            n: raid.endsAt
              ? Math.max(0, Math.floor((new Date(raid.endsAt).getTime() - Date.now()) / 60000))
              : 0,
            l: '남은 시간',
            unit: '분',
          },
        ].map((s) => (
          <div
            key={s.l}
            className="rounded-[18px] bg-gradient-to-br from-mint-50/80 to-ocean-50/70 px-2 py-3 text-center"
          >
            <p className="text-[19px] font-extrabold leading-none tracking-[-0.03em] text-gray-950">
              {formatCount(s.n)}
              {s.unit && <span className="ml-0.5 text-[12px] font-extrabold text-gray-500">{s.unit}</span>}
            </p>
            <p className="mt-1.5 text-[10px] font-bold text-gray-500">{s.l}</p>
          </div>
        ))}
      </div>

      <div className="mb-1.5 h-2 overflow-hidden rounded-full bg-gray-100">
        <div
          className="h-full rounded-full bg-gradient-to-r from-primary-500 to-ocean-500 transition-all duration-500"
          style={{ width: `${Math.min(progressRate, 100)}%` }}
        />
      </div>
      <div className="mb-4 flex justify-between text-[11px] font-bold text-gray-500">
        <span>{raid.participantCount}/{raid.targetCount}명</span>
        <span>{progressRate}% 달성</span>
      </div>

      <button
        onClick={() => navigate(ROUTES.RAID)}
        className="w-full rounded-2xl bg-gradient-to-r from-primary-500 to-mint-500 py-3.5 text-sm font-extrabold text-white shadow-[0_12px_26px_rgba(34,197,94,0.22)] transition-all active:scale-[0.99]"
      >
        클린업 참여하기
      </button>
    </div>
  )
}
