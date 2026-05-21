import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Bell } from 'lucide-react'
import { notificationApi } from '@/api/notification'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import turtleDefaultImage from '@/assets/turtle_default.png'

export default function GlobalHeader() {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())

  const { data: unreadData } = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: notificationApi.getUnreadCount,
    enabled: isLoggedIn,
  })

  const unreadCount = unreadData?.count ?? 0

  return (
    <header className="sticky top-0 z-40 flex h-14 items-center justify-between border-b border-white/35 bg-white/70 px-4 shadow-[0_8px_24px_rgba(15,23,42,0.06)] backdrop-blur-xl">
      <h1
        className="flex cursor-pointer items-center gap-1.5 text-[23px] font-black tracking-[-0.045em] text-gray-950"
        onClick={() => navigate(ROUTES.HOME)}
      >
        <span className="drop-shadow-[0_1px_0_rgba(15,23,42,0.16)]">Echo</span>
        <span className="inline-block pr-1 bg-gradient-to-r from-primary-600 via-mint-500 to-ocean-600 bg-clip-text text-transparent drop-shadow-[0_1px_0_rgba(15,118,110,0.18)]">
          Turtle
        </span>
        <img
          src={turtleDefaultImage}
          alt="EchoTurtle"
          className="h-8 w-10 object-contain"
        />
      </h1>

      <div className="flex items-center gap-2">
        {isLoggedIn ? (
          <button
            onClick={() => navigate(ROUTES.NOTIFICATIONS)}
            className="relative flex h-9 w-9 items-center justify-center rounded-full border border-white/50 bg-white/70 shadow-[0_8px_18px_rgba(15,23,42,0.08)]"
          >
            <Bell size={18} strokeWidth={2} className="text-gray-500" />
            {unreadCount > 0 && (
              <span className="absolute -right-1.5 -top-1.5 min-w-[16px] rounded-full bg-red-500 px-1 text-center text-[9px] font-extrabold leading-4 text-white">
                {unreadCount > 99 ? '99+' : unreadCount}
              </span>
            )}
          </button>
        ) : (
          <button
            onClick={() => navigate(ROUTES.LOGIN)}
            className="rounded-full bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 px-3 py-1.5 text-[12px] font-bold text-white shadow-[0_12px_24px_rgba(14,165,233,0.2)] transition-all hover:brightness-105"
          >
            로그인
          </button>
        )}
      </div>
    </header>
  )
}
