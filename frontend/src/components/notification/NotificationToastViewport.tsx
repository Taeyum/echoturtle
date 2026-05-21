import { useEffect } from 'react'
import { useMutation, useQueryClient, type InfiniteData } from '@tanstack/react-query'
import { X } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { notificationApi } from '@/api/notification'
import { normalizeNotificationText } from '@/api/mappers/notificationMapper'
import { ROUTES } from '@/constants/routes'
import { useNotificationToastStore } from '@/stores/useNotificationToastStore'
import type { NotificationDto, NotificationListResponse } from '@/types/notification'
import { normalizeNotificationLink } from '@/utils/notificationLink'

function iconFor(type: NotificationDto['type']) {
  if (type === 'RAID_START_REMINDER') return '⏰'
  if (type === 'RAID_START') return '🚀'
  if (type === 'RAID_END') return '🏁'
  if (type === 'RAID_CANCELLED') return '✖'
  if (type === 'PARTICIPATION_APPROVED') return '✓'
  if (type === 'POINTS_EARNED') return '🏆'
  return '📣'
}

function updateNotificationListCaches(
  queryClient: ReturnType<typeof useQueryClient>,
  notificationId: string,
) {
  const listQueries = queryClient.getQueriesData<InfiniteData<NotificationListResponse, unknown>>({
    queryKey: ['notifications', 'list'],
  })

  const snapshots = listQueries.map(([queryKey, data]) => [queryKey, data] as const)

  for (const [queryKey] of listQueries) {
    const filter = queryKey[2]
    queryClient.setQueryData<InfiniteData<NotificationListResponse, unknown> | undefined>(queryKey, (current) => {
      if (!current) return current

      return {
        ...current,
        pages: current.pages.map((page) => ({
          ...page,
          items:
            filter === 'unread'
              ? page.items.filter((item) => item.notificationId !== notificationId)
              : page.items.map((item) =>
                  item.notificationId === notificationId && !item.isRead
                    ? { ...item, isRead: true, readAt: new Date().toISOString() }
                    : item,
                ),
        })),
      }
    })
  }

  return snapshots
}

function ToastCard({
  id,
  notification,
  onDismiss,
}: {
  id: string
  notification: NotificationDto
  onDismiss: (id: string) => void
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const markReadMutation = useMutation({
    mutationFn: () => notificationApi.markRead(notification.notificationId),
    onMutate: async () => {
      await queryClient.cancelQueries({ queryKey: ['notifications', 'unread-count'] })
      await queryClient.cancelQueries({ queryKey: ['notifications', 'list'] })

      const previousUnread = queryClient.getQueryData<{ count: number }>(['notifications', 'unread-count'])
      const previousLists = updateNotificationListCaches(queryClient, notification.notificationId)

      if (!notification.isRead && previousUnread) {
        queryClient.setQueryData(['notifications', 'unread-count'], {
          count: Math.max(0, previousUnread.count - 1),
        })
      }

      return { previousUnread, previousLists }
    },
    onError: (_error, _vars, context) => {
      if (context?.previousUnread) {
        queryClient.setQueryData(['notifications', 'unread-count'], context.previousUnread)
      }
      if (context?.previousLists) {
        for (const [queryKey, data] of context.previousLists) {
          queryClient.setQueryData(queryKey, data)
        }
      }
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'unread-count'] })
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'list'] })
    },
  })

  useEffect(() => {
    const timeout = window.setTimeout(() => {
      onDismiss(id)
    }, 4500)

    return () => {
      window.clearTimeout(timeout)
    }
  }, [id, onDismiss])

  async function markReadIfNeeded() {
    if (notification.isRead || markReadMutation.isPending) return
    await markReadMutation.mutateAsync()
  }

  function handleOpen() {
    void markReadIfNeeded()
    onDismiss(id)
    navigate(normalizeNotificationLink(notification.linkUrl) || ROUTES.NOTIFICATIONS)
  }

  function handleDismissClick(event: React.MouseEvent<HTMLButtonElement>) {
    event.stopPropagation()
    onDismiss(id)
  }

  function handleMarkReadClick(event: React.MouseEvent<HTMLButtonElement>) {
    event.stopPropagation()
    void markReadIfNeeded().finally(() => {
      onDismiss(id)
    })
  }

  return (
    <div className="pointer-events-auto relative overflow-hidden rounded-[22px] border border-white/50 bg-white/88 shadow-[0_24px_50px_rgba(15,23,42,0.14)] backdrop-blur-xl">
      <button
        onClick={handleOpen}
        className="flex w-full items-start gap-3 px-4 py-3 pr-12 text-left transition-colors hover:bg-emerald-50/70"
      >
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-emerald-50 text-lg">
          {iconFor(notification.type)}
        </div>
        <div className="min-w-0 flex-1">
          <p className="truncate text-[13px] font-extrabold text-slate-900">{normalizeNotificationText(notification.title)}</p>
          <p className="mt-1 line-clamp-2 text-[11px] font-medium leading-relaxed text-slate-500">
            {normalizeNotificationText(notification.body)}
          </p>
        </div>
      </button>

      <div className="flex items-center justify-between border-t border-slate-100/80 px-4 py-2">
        <p className="text-[10px] font-semibold text-slate-400">새 알림</p>
        {!notification.isRead && (
          <button
            onClick={handleMarkReadClick}
            disabled={markReadMutation.isPending}
            className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700 transition-colors hover:bg-emerald-100 disabled:opacity-50"
          >
            읽음 처리
          </button>
        )}
      </div>

      <button
        onClick={handleDismissClick}
        className="absolute right-3 top-3 rounded-full bg-white/80 p-1 text-slate-400 transition-colors hover:text-slate-600"
        aria-label="dismiss notification toast"
      >
        <X size={14} />
      </button>
    </div>
  )
}

export default function NotificationToastViewport() {
  const items = useNotificationToastStore((s) => s.items)
  const dismiss = useNotificationToastStore((s) => s.dismiss)

  if (items.length === 0) return null

  return (
    <div className="pointer-events-none fixed inset-x-0 top-16 z-[70] flex flex-col gap-2 px-4">
      <div className="mx-auto flex w-full max-w-md flex-col gap-2">
        {items.map((item) => (
          <div key={item.id} className="relative">
            <ToastCard id={item.id} notification={item.notification} onDismiss={dismiss} />
          </div>
        ))}
      </div>
    </div>
  )
}
