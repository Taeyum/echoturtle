import { useState, useCallback } from 'react'
import { pushApi } from '@/api/push'
import { urlBase64ToUint8Array } from '@/api/pushUtils'
import { VAPID_PUBLIC_KEY } from '@/config/features'

const SUBSCRIPTION_ID_KEY = 'push_subscription_id'

type PermissionState = 'default' | 'granted' | 'denied'

interface PushSubscriptionHookResult {
  permission: PermissionState
  isSubscribed: boolean
  isLoading: boolean
  error: string | null
  subscribe: () => Promise<void>
  unsubscribe: () => Promise<void>
}

/**
 * Web Push 구독 상태를 관리하는 React hook.
 *
 * 브라우저 Notification API와 PushManager를 통해 구독 등록/해제를 처리하며,
 * 서버 측 구독 ID를 localStorage에 보관한다.
 *
 * @returns 구독 상태 및 subscribe/unsubscribe 액션
 */
export function usePushSubscription(): PushSubscriptionHookResult {
  const [permission, setPermission] = useState<PermissionState>(() => {
    if (typeof window === 'undefined' || !('Notification' in window)) return 'denied'
    return Notification.permission as PermissionState
  })
  const [isSubscribed, setIsSubscribed] = useState<boolean>(() => {
    return !!localStorage.getItem(SUBSCRIPTION_ID_KEY)
  })
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const subscribe = useCallback(async () => {
    if (!('serviceWorker' in navigator) || !('PushManager' in window)) {
      setError('이 브라우저는 Web Push를 지원하지 않습니다.')
      return
    }

    setIsLoading(true)
    setError(null)

    try {
      const result = await Notification.requestPermission()
      setPermission(result as PermissionState)

      if (result !== 'granted') {
        return
      }

      const registration = await navigator.serviceWorker.ready

      if (!VAPID_PUBLIC_KEY) {
        setError('VAPID 키가 설정되지 않았습니다.')
        return
      }

      const pushSubscription = await registration.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: urlBase64ToUint8Array(VAPID_PUBLIC_KEY) as BufferSource,
      })

      const subscriptionJson = pushSubscription.toJSON()
      const { data } = await pushApi.upsertSubscription({
        endpoint: pushSubscription.endpoint,
        expirationTime: subscriptionJson.expirationTime ?? null,
        keys: {
          p256dh: subscriptionJson.keys?.p256dh ?? '',
          auth: subscriptionJson.keys?.auth ?? '',
        },
      })

      localStorage.setItem(SUBSCRIPTION_ID_KEY, data.subscriptionId)
      setIsSubscribed(true)
    } catch (err) {
      const message = err instanceof Error ? err.message : '구독 등록 중 오류가 발생했습니다.'
      setError(message)
    } finally {
      setIsLoading(false)
    }
  }, [])

  const unsubscribe = useCallback(async () => {
    setIsLoading(true)
    setError(null)

    try {
      const registration = await navigator.serviceWorker.ready
      const pushSubscription = await registration.pushManager.getSubscription()

      if (pushSubscription) {
        await pushSubscription.unsubscribe()
      }

      const subscriptionId = localStorage.getItem(SUBSCRIPTION_ID_KEY)
      if (subscriptionId) {
        await pushApi.deleteSubscription(subscriptionId)
        localStorage.removeItem(SUBSCRIPTION_ID_KEY)
      }

      setIsSubscribed(false)
    } catch (err) {
      const message = err instanceof Error ? err.message : '구독 해제 중 오류가 발생했습니다.'
      setError(message)
    } finally {
      setIsLoading(false)
    }
  }, [])

  return { permission, isSubscribed, isLoading, error, subscribe, unsubscribe }
}
