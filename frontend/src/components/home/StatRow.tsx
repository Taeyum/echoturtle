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
      className="grid gap-[1px] bg-gray-100 flex-shrink-0"
      style={{ gridTemplateColumns: `repeat(${items.length}, 1fr)` }}
    >
      {items.map((item) => (
        <div key={item.label} className="bg-white py-4 px-2 text-center">
          <p className={`text-xl font-extrabold leading-none ${item.color ?? 'text-gray-900'}`}>
            {formatCount(item.value)}
          </p>
          <p className="text-[10px] font-semibold text-gray-400 mt-1">{item.label}</p>
        </div>
      ))}
    </div>
  )
}
