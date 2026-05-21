import { pushApi } from '@/api/push'
import { toPushSubscriptionRequest } from '@/api/mappers/notificationMapper'

const PUSH_SUBSCRIPTION_ID_KEY = 'push_subscription_id'
const VAPID_PUBLIC_KEY = import.meta.env.VITE_VAPID_PUBLIC_KEY as string | undefined

function getHttpStatus(err: unknown): number | undefined {
  return (err as { status?: number })?.status
    ?? (err as { response?: { status?: number } })?.response?.status
}

function toUint8Array(base64String: string) {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4)
  const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/')
  const rawData = window.atob(base64)
  const outputArray = new Uint8Array(rawData.length)

  for (let i = 0; i < rawData.length; ++i) {
    outputArray[i] = rawData.charCodeAt(i)
  }
  return outputArray
}

async function getServiceWorkerRegistration() {
  if (!('serviceWorker' in navigator)) throw new Error('SERVICE_WORKER_NOT_SUPPORTED')

  const existing = await navigator.serviceWorker.getRegistration()
  if (existing) return existing

  await navigator.serviceWorker.register('/sw.js')
  return navigator.serviceWorker.ready
}

export async function registerPushSubscription() {
  if (!('Notification' in window)) throw new Error('NOTIFICATION_NOT_SUPPORTED')
  if (!('PushManager' in window)) throw new Error('PUSH_NOT_SUPPORTED')

  if (Notification.permission === 'denied') throw new Error('NOTIFICATION_PERMISSION_DENIED')

  if (Notification.permission !== 'granted') {
    const permission = await Notification.requestPermission()
    if (permission !== 'granted') throw new Error('NOTIFICATION_PERMISSION_DENIED')
  }

  const registration = await getServiceWorkerRegistration()
  let subscription = await registration.pushManager.getSubscription()

  if (!subscription) {
    if (!VAPID_PUBLIC_KEY) throw new Error('VAPID_KEY_NOT_SET')
    subscription = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: toUint8Array(VAPID_PUBLIC_KEY),
    })
  }

  const body = toPushSubscriptionRequest(subscription)
  const { data } = await pushApi.upsertSubscription(body)
  const subscriptionId = data.subscriptionId?.trim()
  if (!subscriptionId) {
    throw new Error('PUSH_SUBSCRIPTION_ID_EMPTY')
  }

  localStorage.setItem(PUSH_SUBSCRIPTION_ID_KEY, subscriptionId)
  return subscriptionId
}

export async function unregisterPushSubscription() {
  const subscriptionId = localStorage.getItem(PUSH_SUBSCRIPTION_ID_KEY)
  if (subscriptionId) {
    try {
      await pushApi.deleteSubscription(subscriptionId)
      localStorage.removeItem(PUSH_SUBSCRIPTION_ID_KEY)
    } catch (err: unknown) {
      if (getHttpStatus(err) === 404) {
        localStorage.removeItem(PUSH_SUBSCRIPTION_ID_KEY)
      } else {
        throw err
      }
    }
  }

  if (!('serviceWorker' in navigator) || !('PushManager' in window)) return
  const registration = await navigator.serviceWorker.getRegistration()
  if (!registration) return

  const subscription = await registration.pushManager.getSubscription()
  if (subscription) await subscription.unsubscribe()
}
