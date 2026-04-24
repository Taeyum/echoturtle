import { pushApi } from '@/api/push'

const PUSH_SUBSCRIPTION_ID_KEY = 'push_subscription_id'
const VAPID_PUBLIC_KEY = import.meta.env.VITE_VAPID_PUBLIC_KEY as string | undefined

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

function toRequestBody(subscription: PushSubscription) {
  const json = subscription.toJSON()
  const p256dh = json.keys?.p256dh
  const auth = json.keys?.auth
  if (!json.endpoint || !p256dh || !auth) throw new Error('INVALID_PUSH_SUBSCRIPTION')

  return {
    endpoint: json.endpoint,
    expirationTime: json.expirationTime ?? null,
    keys: { p256dh, auth },
  }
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

  const body = toRequestBody(subscription)
  const { data } = await pushApi.upsertSubscription(body)
  localStorage.setItem(PUSH_SUBSCRIPTION_ID_KEY, data.subscriptionId)
  return data.subscriptionId
}

export async function unregisterPushSubscription() {
  const subscriptionId = localStorage.getItem(PUSH_SUBSCRIPTION_ID_KEY)
  if (subscriptionId) {
    try {
      await pushApi.deleteSubscription(subscriptionId)
    } finally {
      localStorage.removeItem(PUSH_SUBSCRIPTION_ID_KEY)
    }
  }

  if (!('serviceWorker' in navigator) || !('PushManager' in window)) return
  const registration = await navigator.serviceWorker.getRegistration()
  if (!registration) return

  const subscription = await registration.pushManager.getSubscription()
  if (subscription) await subscription.unsubscribe()
}
