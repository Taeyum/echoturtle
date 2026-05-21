import { motion } from 'framer-motion'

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

interface WebPushToggleProps {
  checked: boolean
  disabled?: boolean
  available?: boolean
  error?: string
  onChange: (value: boolean) => void
}

export function WebPushToggle({
  checked,
  disabled = false,
  available = true,
  error,
  onChange,
}: WebPushToggleProps) {
  return (
    <div className="rounded-[20px] bg-white/72 px-3.5 py-3">
      <div className="flex items-center justify-between gap-3">
        <div>
          <p className="text-[13px] font-bold text-slate-800">웹 푸시 알림</p>
          <p className="text-[10px] font-semibold text-slate-400">
            브라우저 알림 권한과 기기 푸시 구독을 함께 관리해요.
          </p>
        </div>
        <Toggle value={checked} onChange={onChange} disabled={disabled || !available} />
      </div>
      {!available && (
        <p className="mt-2 text-[10px] font-semibold text-slate-400">
          현재 환경에서는 웹 푸시 기능이 비활성화되어 있어요.
        </p>
      )}
      {error && <p className="mt-2 text-[10px] font-semibold text-red-400">{error}</p>}
    </div>
  )
}
