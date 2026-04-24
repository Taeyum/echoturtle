import { formatCount } from '@/utils/format'

interface StatItem {
  value: number
  label: string
  color?: string
}

interface StatRowProps {
  items: StatItem[]
}

export default function StatRow({ items }: StatRowProps) {
  return (
    <div
      className="mx-4 mt-3 grid gap-3 flex-shrink-0"
      style={{ gridTemplateColumns: `repeat(${items.length}, 1fr)` }}
    >
      {items.map((item) => (
        <div key={item.label} className="rounded-[22px] border border-white/45 bg-white/52 py-4 px-2 text-center backdrop-blur-md shadow-[0_14px_34px_rgba(15,23,42,0.08)]">
          <p className={`text-xl font-extrabold leading-none ${item.color ?? 'text-gray-900'}`}>
            {formatCount(item.value)}
          </p>
          <p className="mt-1 text-[10px] font-semibold text-slate-500">{item.label}</p>
        </div>
      ))}
    </div>
  )
}
