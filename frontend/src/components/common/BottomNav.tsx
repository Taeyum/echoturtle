import { NavLink } from 'react-router-dom'
import { Home, ScrollText, Waves, Turtle } from 'lucide-react'
import { ROUTES } from '@/constants/routes'
import type { LucideIcon } from 'lucide-react'

const NAV_ITEMS: { to: string; label: string; Icon: LucideIcon }[] = [
  { to: ROUTES.HOME,        label: '홈',        Icon: Home       },
  { to: ROUTES.RECORD_LIST, label: '기록',      Icon: ScrollText },
  { to: ROUTES.RAID,        label: '클린업',    Icon: Waves      },
  { to: ROUTES.TURTLE,      label: '내 거북이', Icon: Turtle     },
]

export default function BottomNav() {
  return (
    <nav className="fixed bottom-0 left-1/2 -translate-x-1/2 w-full max-w-[430px] bg-white border-t border-gray-100 safe-bottom z-50">
      <ul className="flex">
        {NAV_ITEMS.map(({ to, label, Icon }) => (
          <li key={to} className="flex-1">
            <NavLink
              to={to}
              end={to === ROUTES.HOME}
              className={({ isActive }) =>
                `flex flex-col items-center py-2 gap-0.5 transition-colors ${
                  isActive ? 'text-primary-600' : 'text-gray-400'
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <Icon size={22} strokeWidth={isActive ? 2.5 : 1.8} />
                  <span className="text-[10px] font-medium">{label}</span>
                  {isActive && (
                    <span className="w-1 h-1 rounded-full bg-primary-500 mt-0.5" />
                  )}
                </>
              )}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
