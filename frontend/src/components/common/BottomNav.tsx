import { NavLink } from 'react-router-dom'
import { Home, ScrollText, Waves, Turtle } from 'lucide-react'
import { ROUTES } from '@/constants/routes'
import type { LucideIcon } from 'lucide-react'

const NAV_ITEMS: { to: string; label: string; Icon: LucideIcon }[] = [
  { to: ROUTES.HOME,        label: '홈',        Icon: Home       },
  { to: ROUTES.RECORD_LIST, label: '기록',      Icon: ScrollText },
  { to: ROUTES.RAID,        label: '플로깅',    Icon: Waves      },
  { to: ROUTES.TURTLE,      label: '내 거북이', Icon: Turtle     },
]

export default function BottomNav() {
  return (
    <nav className="safe-bottom fixed bottom-0 left-1/2 z-30 w-full max-w-[430px] -translate-x-1/2 border-t border-white/55 bg-white/82 shadow-[0_-14px_34px_rgba(15,23,42,0.12)] backdrop-blur-2xl">
      <ul className="flex px-2 py-1.5">
        {NAV_ITEMS.map(({ to, label, Icon }) => (
          <li key={to} className="flex-1">
            <NavLink
              to={to}
              end={to === ROUTES.HOME}
              className={({ isActive }) =>
                `mx-1 flex min-h-[58px] flex-col items-center justify-center gap-1 rounded-2xl transition-all duration-200 ${
                  isActive
                    ? 'bg-gradient-to-br from-primary-50 to-ocean-50 text-primary-700 shadow-[0_8px_18px_rgba(15,118,110,0.12)]'
                    : 'text-slate-500 active:bg-slate-100/70'
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <Icon size={isActive ? 27 : 25} strokeWidth={isActive ? 2.8 : 2.1} />
                  <span className={`text-[10px] ${isActive ? 'font-extrabold' : 'font-bold'}`}>{label}</span>
                </>
              )}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
