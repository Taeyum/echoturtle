import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Bell } from 'lucide-react'
import { userApi } from '@/api/user'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from './TurtleIcon'
import type { Notification } from '@/types'

export default function GlobalHeader() {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const [showNoNotif, setShowNoNotif] = useState(false)
  const [showNotifPanel, setShowNotifPanel] = useState(false)

  const { data: unreadData } = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: () => userApi.getUnreadCount().then((r) => r.data),
    enabled: isLoggedIn,
  })
  const unreadCount = unreadData?.count ?? 0

  const { data: notifData } = useQuery({
    queryKey: ['notifications'],
    queryFn: () => userApi.getNotifications({ page: 1, size: 20 }).then((r) => r.data),
    enabled: isLoggedIn && showNotifPanel,
  })
  const notifications = notifData?.items ?? []

  function handleBellClick() {
    if (unreadCount === 0) {
      setShowNoNotif(true)
      setTimeout(() => setShowNoNotif(false), 2000)
    } else {
      setShowNotifPanel((p) => !p)
    }
  }

  return (
    <>
      <header className="sticky top-0 z-40 flex h-14 items-center justify-between border-b border-white/35 bg-white/70 px-4 backdrop-blur-xl shadow-[0_8px_24px_rgba(15,23,42,0.06)]">
        <h1
          className="text-lg font-extrabold text-gray-900 flex items-center gap-1.5 cursor-pointer"
          onClick={() => navigate(ROUTES.HOME)}
        >
          Echo<span className="text-primary-500">Turtle</span>
          <TurtleIcon size={22} />
        </h1>
        <div className="flex items-center gap-2">
          {isLoggedIn ? (
            <button
              onClick={handleBellClick}
              className="relative flex h-9 w-9 items-center justify-center rounded-full border border-white/50 bg-white/70 shadow-[0_8px_18px_rgba(15,23,42,0.08)]"
            >
              <Bell size={18} strokeWidth={2} className="text-gray-500" />
              {unreadCount > 0 && (
                <span className="absolute -top-0.5 -right-0.5 w-2.5 h-2.5 rounded-full bg-red-400 border-2 border-white" />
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

      {/* 알림 없음 토스트 */}
      <AnimatePresence>
        {showNoNotif && (
          <motion.div
            initial={{ opacity: 0, y: -20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            transition={{ type: 'spring', stiffness: 400, damping: 25 }}
            className="absolute top-16 left-0 right-0 mx-auto w-fit z-50 bg-gray-800 text-white text-[13px] font-semibold px-5 py-2.5 rounded-full shadow-float"
          >
            새로운 알림이 없어요
          </motion.div>
        )}
      </AnimatePresence>

      {/* 알림 패널 */}
      <AnimatePresence>
        {showNotifPanel && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 z-40"
              onClick={() => setShowNotifPanel(false)}
            />
            <motion.div
              initial={{ opacity: 0, y: -10 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -10 }}
              transition={{ type: 'spring', stiffness: 400, damping: 25 }}
              className="fixed top-16 right-4 z-50 w-[calc(100%-32px)] max-w-[340px] overflow-hidden rounded-[24px] border border-white/45 bg-white/78 shadow-[0_22px_48px_rgba(15,23,42,0.16)] backdrop-blur-xl"
            >
              <div className="flex items-center justify-between px-4 py-3 border-b border-gray-100">
                <span className="text-[14px] font-extrabold text-gray-900">알림</span>
                <button
                  onClick={() => {
                    userApi.readAllNotifications()
                    setShowNotifPanel(false)
                  }}
                  className="text-[11px] font-bold text-primary-500"
                >
                  모두 읽음
                </button>
              </div>
              <div className="max-h-[320px] overflow-y-auto">
                {notifications.length > 0 ? (
                  notifications.map((n: Notification) => (
                    <div
                      key={n.notificationId}
                      onClick={() => {
                        if (n.linkUrl) navigate(n.linkUrl)
                        setShowNotifPanel(false)
                      }}
                      className={`flex items-start gap-3 px-4 py-3 cursor-pointer hover:bg-gray-50 transition-colors border-b border-gray-50 last:border-0 ${
                        !n.isRead ? 'bg-primary-50/30' : ''
                      }`}
                    >
                      <div className="w-8 h-8 rounded-full bg-gray-100 flex items-center justify-center text-sm flex-shrink-0 mt-0.5">
                        {n.type === 'raid_start' ? '🎯' : n.type === 'points_earned' ? '✨' : '🔔'}
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className={`text-[13px] font-bold truncate ${!n.isRead ? 'text-gray-900' : 'text-gray-600'}`}>{n.title}</p>
                        <p className="text-[11px] font-medium text-gray-400 truncate">{n.body}</p>
                        <p className="text-[10px] font-medium text-gray-300 mt-0.5">
                          {new Date(n.createdAt).toLocaleDateString('ko-KR', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })}
                        </p>
                      </div>
                      {!n.isRead && <div className="w-2 h-2 rounded-full bg-primary-500 flex-shrink-0 mt-2" />}
                    </div>
                  ))
                ) : (
                  <div className="py-8 text-center text-[13px] font-medium text-gray-300">알림이 없어요</div>
                )}
              </div>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </>
  )
}
