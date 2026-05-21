import { useInfiniteQuery, useMutation, useQuery, useQueryClient, type InfiniteData } from '@tanstack/react-query'
import { notificationApi, type NotificationFilter } from '@/api/notification'
import { toNotificationViewModel } from '@/api/mappers/notificationMapper'
import type {
  NotificationListResponse,
  NotificationViewModel,
  ReadAllResponse,
} from '@/types/notification'

const UNREAD_QUERY_KEY = ['notifications', 'unread-count'] as const

function updateNotificationPages(
  data: InfiniteData<NotificationListResponse, unknown> | undefined,
  updater: (page: NotificationListResponse) => NotificationListResponse,
) {
  if (!data) return data
  return {
    ...data,
    pages: data.pages.map(updater),
  }
}

function flattenNotifications(
  data: InfiniteData<NotificationListResponse, unknown> | undefined,
): NotificationViewModel[] {
  return data?.pages.flatMap((page) => page.items.map(toNotificationViewModel)) ?? []
}

export function useNotificationList(filter: NotificationFilter) {
  const queryClient = useQueryClient()
  const queryKey = ['notifications', 'list', filter] as const

  const unreadCountQuery = useQuery({
    queryKey: UNREAD_QUERY_KEY,
    queryFn: notificationApi.getUnreadCount,
  })

  const listQuery = useInfiniteQuery({
    queryKey,
    queryFn: ({ pageParam }) => notificationApi.list(pageParam, 20, filter),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  })

  const markReadMutation = useMutation({
    mutationFn: (notificationId: string) => notificationApi.markRead(notificationId),
    onMutate: async (notificationId) => {
      await queryClient.cancelQueries({ queryKey })
      await queryClient.cancelQueries({ queryKey: UNREAD_QUERY_KEY })

      const previousList = queryClient.getQueryData<InfiniteData<NotificationListResponse, unknown>>(queryKey)
      const previousUnread = queryClient.getQueryData<{ count: number }>(UNREAD_QUERY_KEY)
      let decreasedUnread = false

      queryClient.setQueryData<InfiniteData<NotificationListResponse, unknown> | undefined>(
        queryKey,
        (current) =>
          updateNotificationPages(current, (page) => ({
            ...page,
            items: page.items.map((item) => {
              if (item.notificationId !== notificationId || item.isRead) return item
              decreasedUnread = true
              return {
                ...item,
                isRead: true,
                readAt: new Date().toISOString(),
              }
            }),
          })),
      )

      if (decreasedUnread && previousUnread) {
        queryClient.setQueryData(UNREAD_QUERY_KEY, {
          count: Math.max(0, previousUnread.count - 1),
        })
      }

      return { previousList, previousUnread }
    },
    onError: (_error, _notificationId, context) => {
      if (context?.previousList) queryClient.setQueryData(queryKey, context.previousList)
      if (context?.previousUnread) queryClient.setQueryData(UNREAD_QUERY_KEY, context.previousUnread)
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey })
      void queryClient.invalidateQueries({ queryKey: UNREAD_QUERY_KEY })
    },
  })

  const markAllReadMutation = useMutation({
    mutationFn: () => notificationApi.markAllRead(),
    onMutate: async () => {
      await queryClient.cancelQueries({ queryKey })
      await queryClient.cancelQueries({ queryKey: UNREAD_QUERY_KEY })

      const previousList = queryClient.getQueryData<InfiniteData<NotificationListResponse, unknown>>(queryKey)
      const previousUnread = queryClient.getQueryData<{ count: number }>(UNREAD_QUERY_KEY)

      queryClient.setQueryData<InfiniteData<NotificationListResponse, unknown> | undefined>(
        queryKey,
        (current) =>
          updateNotificationPages(current, (page) => ({
            ...page,
            items: page.items.map((item) => ({
              ...item,
              isRead: true,
              readAt: item.readAt ?? new Date().toISOString(),
            })),
          })),
      )
      queryClient.setQueryData(UNREAD_QUERY_KEY, { count: 0 })

      return { previousList, previousUnread }
    },
    onError: (_error, _vars, context) => {
      if (context?.previousList) queryClient.setQueryData(queryKey, context.previousList)
      if (context?.previousUnread) queryClient.setQueryData(UNREAD_QUERY_KEY, context.previousUnread)
    },
    onSuccess: (result: ReadAllResponse) => {
      if (result.updated === 0) {
        queryClient.setQueryData(UNREAD_QUERY_KEY, { count: 0 })
      }
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey })
      void queryClient.invalidateQueries({ queryKey: UNREAD_QUERY_KEY })
    },
  })

  const notifications = flattenNotifications(listQuery.data)

  return {
    ...listQuery,
    notifications,
    unreadCount: unreadCountQuery.data?.count ?? 0,
    markRead: (notificationId: string) => markReadMutation.mutateAsync(notificationId),
    markReadState: markReadMutation,
    markAllRead: () => markAllReadMutation.mutateAsync(),
    markAllReadState: markAllReadMutation,
  }
}
