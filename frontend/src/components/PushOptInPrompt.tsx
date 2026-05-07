import { useState } from 'react'
import { usePushSubscription } from '@/hooks/usePushSubscription'
import Button from '@/components/common/Button'

const DISMISS_KEY = 'push_prompt_dismissed_until'
const DISMISS_DAYS = 7

function isDismissed(): boolean {
  const until = localStorage.getItem(DISMISS_KEY)
  if (!until) return false
  return Date.now() < parseInt(until, 10)
}

function dismiss() {
  const until = Date.now() + DISMISS_DAYS * 24 * 60 * 60 * 1000
  localStorage.setItem(DISMISS_KEY, String(until))
}

/**
 * Web Push 알림 수신 동의를 유도하는 opt-in 카드 컴포넌트.
 *
 * 권한 상태가 'default'이고 7일 이내 dismiss한 이력이 없을 때만 노출된다.
 * 권한이 'denied'인 경우에는 브라우저 설정 안내 메시지를 표시한다.
 *
 * @returns 동의 카드 또는 거부 안내 메시지, 또는 null
 */
export default function PushOptInPrompt() {
  const { permission, isLoading, subscribe } = usePushSubscription()
  const [visible, setVisible] = useState(() => !isDismissed())

  if (permission === 'granted') return null

  if (permission === 'denied') {
    return (
      <div className="rounded-xl border border-gray-200 bg-gray-50 p-4 text-sm text-gray-500">
        알림이 차단되어 있습니다. 브라우저 설정에서 이 사이트의 알림 권한을 허용하면 청소 이벤트 소식을 받을 수 있습니다.
      </div>
    )
  }

  if (!visible) return null

  function handleDismiss() {
    dismiss()
    setVisible(false)
  }

  async function handleSubscribe() {
    await subscribe()
    setVisible(false)
  }

  return (
    <div className="rounded-xl border border-primary-200 bg-primary-50 p-4">
      <p className="mb-1 text-sm font-semibold text-primary-700">청소 이벤트 알림 받기</p>
      <p className="mb-3 text-xs text-gray-600">
        레이드 시작, 완료 등 중요한 소식을 실시간으로 알려드립니다.
      </p>
      <div className="flex gap-2">
        <Button size="sm" variant="primary" loading={isLoading} onClick={() => void handleSubscribe()}>
          알림 받기
        </Button>
        <Button size="sm" variant="ghost" disabled={isLoading} onClick={handleDismiss}>
          지금은 안 함
        </Button>
      </div>
    </div>
  )
}
