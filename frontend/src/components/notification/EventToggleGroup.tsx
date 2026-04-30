import { motion } from 'framer-motion'
import { featureFlags } from '@/config/featureFlags'
import type { NotificationPreferencePatchRequest, NotificationPreferenceResponse } from '@/types/notification'

function Toggle({
  value,
  onChange,
  disabled = false,
}: {
  value: boolean
  onChange: (v: boolean) => void
  disabled?: boolean
}) {
  return (
    <button
      onClick={() => onChange(!value)}
      disabled={disabled}
      className="relative h-6 w-11 flex-shrink-0 rounded-full transition-colors duration-200 disabled:opacity-50"
      style={{ background: value ? '#14b8a6' : 'rgba(148,163,184,0.28)' }}
    >
      <motion.div
        className="absolute top-[3px] h-[18px] w-[18px] rounded-full bg-white shadow-sm"
        animate={{ left: value ? 21 : 3 }}
        transition={{ type: 'spring', stiffness: 500, damping: 30 }}
      />
    </button>
  )
}

interface EventToggleGroupProps {
  preference: NotificationPreferenceResponse
  disabled?: boolean
  onPatch: (patch: NotificationPreferencePatchRequest) => void
}

export function EventToggleGroup({ preference, disabled = false, onPatch }: EventToggleGroupProps) {
  const items: Array<{
    key:
      | 'raidStartEnabled'
      | 'raidCancelledEnabled'
      | 'participationApprovedEnabled'
      | 'pointsEarnedEnabled'
      | 'raidEndEnabled'
    label: string
    description: string
    value: boolean
  }> = [
    {
      key: 'raidCancelledEnabled',
      label: '레이드 취소 알림',
      description: '참여한 레이드가 취소되면 안내를 받아요.',
      value: preference.raidCancelledEnabled,
    },
    {
      key: 'participationApprovedEnabled',
      label: '참여 승인 알림',
      description: 'QR 인증이 완료되면 안내를 받아요.',
      value: preference.participationApprovedEnabled,
    },
    {
      key: 'pointsEarnedEnabled',
      label: '포인트 획득 알림',
      description: '포인트 적립이나 보상 소식을 받아요.',
      value: preference.pointsEarnedEnabled,
    },
    {
      key: 'raidEndEnabled',
      label: '레이드 종료 알림',
      description: '진행 중인 레이드 종료 소식을 받아요.',
      value: preference.raidEndEnabled,
    },
  ]

  if (featureFlags.raidStartNotification) {
    items.unshift({
      key: 'raidStartEnabled',
      label: '레이드 시작 알림',
      description: '레이드가 시작될 때 안내를 받아요.',
      value: preference.raidStartEnabled,
    })
  }

  return (
    <div className="space-y-3">
      {items.map((item) => (
        <div
          key={item.key}
          className="flex items-center justify-between rounded-[20px] bg-white/72 px-3.5 py-3"
        >
          <div>
            <p className="text-[13px] font-bold text-slate-800">{item.label}</p>
            <p className="text-[10px] font-semibold text-slate-400">{item.description}</p>
          </div>
          <Toggle
            value={item.value}
            onChange={(value) => onPatch({ [item.key]: value })}
            disabled={disabled}
          />
        </div>
      ))}
    </div>
  )
}
