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
      className="mx-5 mt-3 grid flex-shrink-0 gap-3"
      style={{ gridTemplateColumns: `repeat(${items.length}, 1fr)` }}
    >
      {items.map((item) => (
        <div key={item.label} className="rounded-[22px] border border-white/70 bg-white/82 px-3 py-4 text-center shadow-[0_10px_26px_rgba(15,118,110,0.06)] backdrop-blur-xl">
          <p className={`text-[22px] font-extrabold leading-none tracking-[-0.03em] ${item.color ?? 'text-gray-950'}`}>
            {formatCount(item.value)}
          </p>
          <p className="mt-1.5 text-[11px] font-bold text-gray-500">{item.label}</p>
        </div>
      ))}
    </div>
  )
}
