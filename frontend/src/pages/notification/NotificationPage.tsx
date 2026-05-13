import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { motion } from 'framer-motion'
import { Bell, ChevronLeft } from 'lucide-react'
import { useNotificationList } from '@/hooks/useNotificationList'
import { ApiError } from '@/types/error'
import type { NotificationType, NotificationViewModel } from '@/types/notification'
import { normalizeNotificationLink } from '@/utils/notificationLink'
import backgroundPng from '@/assets/background.png'

function formatNotificationTime(value: Date) {
  return value.toLocaleString('ko-KR', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function notificationEmoji(type: NotificationType) {
  if (type === 'raid_start_reminder') return '⏰'
  if (type === 'raid_start') return '🚀'
  if (type === 'raid_end') return '🏁'
  if (type === 'raid_cancelled') return '✖'
  if (type === 'participation_approved') return '✓'
  if (type === 'points_earned') return '🏆'
  return '📣'
}

export default function NotificationPage() {
  const navigate = useNavigate()
  const [filter, setFilter] = useState<'all' | 'unread'>('unread')
  const [actionError, setActionError] = useState<string | null>(null)
  const {
    notifications,
    isLoading,
    isError,
    hasNextPage,
    isFetchingNextPage,
    fetchNextPage,
    markRead,
    markReadState,
    markAllRead,
    markAllReadState,
  } = useNotificationList(filter)

  async function handleNotificationClick(notification: NotificationViewModel) {
    setActionError(null)
    if (!notification.isRead) {
      await markRead(notification.id)
    }

    const linkUrl = normalizeNotificationLink(notification.linkUrl)
    if (linkUrl) {
      navigate(linkUrl)
    }
  }

  async function handleMarkAllRead() {
    setActionError(null)
    try {
      await markAllRead()
    } catch (error) {
      if (error instanceof ApiError && error.status === 429) {
        setActionError(error.message)
        return
      }
      setActionError('읽음 처리 중 오류가 발생했습니다.')
    }
  }

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/45 blur-3xl" />
        <div className="absolute left-[-48px] top-24 h-36 w-36 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-56px] top-44 h-44 w-44 rounded-full bg-sky-200/35 blur-3xl" />
      </div>

      <header className="relative z-10 flex h-14 items-center justify-between px-4">
        <button
          onClick={() => navigate(-1)}
          className="inline-flex items-center gap-1 rounded-full border border-white/45 bg-white/70 px-3 py-1.5 text-[12px] font-bold text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <ChevronLeft size={14} />
          뒤로
        </button>
        <button
          onClick={() => void handleMarkAllRead()}
          disabled={markAllReadState.isPending || notifications.length === 0}
          className="rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1.5 text-[11px] font-bold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)] disabled:opacity-50"
        >
          모두 읽음
        </button>
      </header>

      <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-24 pt-1">
        <motion.section
          initial={{ opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.45 }}
          className="relative overflow-hidden rounded-[30px] border border-white/45 bg-white/58 p-5 shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl"
        >
          <div className="absolute inset-0 bg-[linear-gradient(135deg,rgba(255,255,255,0.24),rgba(110,231,183,0.08),rgba(125,211,252,0.16))]" />
          <div className="relative flex items-start justify-between gap-4">
            <div>
              <p className="text-[26px] font-black leading-[1.2] text-slate-900">
                알림
                <br />
                최신 소식을 모아봤어요
              </p>
              <p className="mt-2 text-[12px] font-medium leading-relaxed text-slate-500">
                레이드와 포인트, 활동 관련 안내를 한 곳에서 확인할 수 있어요.
              </p>
            </div>
            <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-white/72 text-slate-600 shadow-[0_10px_24px_rgba(15,23,42,0.08)]">
              <Bell size={20} />
            </div>
          </div>
        </motion.section>

        <section className="mt-4 rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
          {actionError && (
            <p className="mb-3 rounded-[14px] bg-red-50 px-3 py-2 text-[11px] font-semibold text-red-500">
              {actionError}
            </p>
          )}
          <div className="mb-4 inline-flex rounded-[18px] bg-white/70 p-1 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
            {[
              { key: 'all' as const, label: '전체' },
              { key: 'unread' as const, label: '안 읽음' },
            ].map((item) => (
              <button
                key={item.key}
                onClick={() => setFilter(item.key)}
                className={`rounded-[14px] px-3 py-2 text-[12px] font-bold transition-all ${
                  filter === item.key ? 'bg-emerald-500 text-white' : 'text-slate-500'
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>

          {isLoading && (
            <p className="py-8 text-center text-[12px] font-medium text-slate-300">알림을 불러오는 중입니다.</p>
          )}
          {isError && (
            <p className="py-8 text-center text-[12px] font-medium text-red-400">알림을 불러오지 못했습니다.</p>
          )}
          {!isLoading && !isError && notifications.length === 0 && (
            <p className="py-8 text-center text-[12px] font-medium text-slate-300">표시할 알림이 없어요.</p>
          )}
          {!isLoading && !isError && notifications.length > 0 && (
            <div className="space-y-3">
              {notifications.map((notification) => (
                <button
                  key={notification.id}
                  onClick={() => void handleNotificationClick(notification)}
                  disabled={markReadState.isPending}
                  className={`flex w-full items-start gap-3 rounded-[22px] px-3.5 py-3 text-left transition-colors ${
                    notification.isRead ? 'bg-white/72' : 'bg-emerald-50/75'
                  }`}
                >
                  <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-white text-lg shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
                    {notificationEmoji(notification.type)}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-3">
                      <p className={`truncate text-[13px] font-extrabold ${notification.isRead ? 'text-slate-700' : 'text-slate-900'}`}>
                        {notification.title}
                      </p>
                      {!notification.isRead && <span className="h-2 w-2 shrink-0 rounded-full bg-emerald-500" />}
                    </div>
                    <p className="mt-1 line-clamp-2 text-[11px] font-medium leading-relaxed text-slate-500">{notification.body}</p>
                    <p className="mt-2 text-[10px] font-semibold text-slate-400">{formatNotificationTime(notification.createdAt)}</p>
                  </div>
                </button>
              ))}

              {hasNextPage && (
                <button
                  onClick={() => void fetchNextPage()}
                  disabled={isFetchingNextPage}
                  className="w-full rounded-[20px] border border-white/45 bg-white/72 py-3 text-[12px] font-bold text-slate-600 disabled:opacity-50"
                >
                  {isFetchingNextPage ? '더 불러오는 중...' : '알림 더 보기'}
                </button>
              )}
            </div>
          )}
        </section>
      </div>
    </div>
  )
}
