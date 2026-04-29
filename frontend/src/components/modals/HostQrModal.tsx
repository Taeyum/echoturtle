import { useEffect, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { RefreshCcw, X } from 'lucide-react'
import QRCode from 'qrcode'
import type { HostQrSession } from '@/types'

interface Props {
  open: boolean
  session: HostQrSession | null
  onClose: () => void
  onReissue: () => void
  reissuing: boolean
}

function buildQrPayload(token: string) {
  return JSON.stringify({ token })
}

function formatIssuedAt(value: string) {
  return new Date(value).toLocaleString('ko-KR', {
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export default function HostQrModal({ open, session, onClose, onReissue, reissuing }: Props) {
  const [qrDataUrl, setQrDataUrl] = useState<string>('')

  useEffect(() => {
    let active = true

    if (!open || !session) return

    QRCode.toDataURL(buildQrPayload(session.qrToken), {
      width: 320,
      margin: 1,
      color: {
        dark: '#0f172a',
        light: '#ffffff',
      },
    }).then((url: string) => {
      if (active) setQrDataUrl(url)
    }).catch(() => {
      if (active) setQrDataUrl('')
    })

    return () => {
      active = false
    }
  }, [open, session])

  return (
    <AnimatePresence>
      {open && session && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 bg-black/60"
            onClick={onClose}
          />

          <motion.div
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 320, damping: 32 }}
            className="fixed bottom-0 left-0 right-0 z-50 rounded-t-[32px] bg-white px-5 pb-8 pt-5 shadow-[0_-24px_60px_rgba(15,23,42,0.18)]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="mb-4 flex items-center justify-between">
              <div>
                <p className="text-[17px] font-extrabold text-slate-900">활성 QR 코드</p>
                <p className="mt-1 text-[12px] font-medium text-slate-500">참여자 인증용 QR입니다</p>
              </div>
              <button
                onClick={onClose}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-slate-100 text-slate-500"
              >
                <X size={16} />
              </button>
            </div>

            <div className="rounded-[28px] border border-emerald-100 bg-gradient-to-br from-emerald-50 via-white to-sky-50 p-5">
              <div className="flex justify-center">
                <div className="rounded-[28px] bg-white p-4 shadow-[0_18px_36px_rgba(15,23,42,0.08)]">
                  {qrDataUrl ? (
                    <img src={qrDataUrl} alt="활성 QR 코드" className="h-[260px] w-[260px] rounded-[20px]" />
                  ) : (
                    <div className="flex h-[260px] w-[260px] items-center justify-center rounded-[20px] bg-slate-100 text-[13px] font-semibold text-slate-500">
                      QR 생성 중...
                    </div>
                  )}
                </div>
              </div>

              <div className="mt-4 rounded-[20px] bg-white/80 px-4 py-3 text-center">
                <p className="text-[11px] font-bold uppercase tracking-[0.18em] text-slate-400">Issued</p>
                <p className="mt-1 text-[13px] font-semibold text-slate-700">{formatIssuedAt(session.issuedAt)}</p>
                <p className="mt-2 text-[11px] font-medium text-slate-400">문제 발생 시 재발급 후 새 QR만 유효합니다</p>
              </div>
            </div>

            <div className="mt-4 grid grid-cols-1 gap-2.5">
              <button
                onClick={onReissue}
                disabled={reissuing}
                className="flex items-center justify-center gap-2 rounded-[20px] border border-slate-200 bg-white py-3.5 text-[14px] font-bold text-slate-700"
              >
                <RefreshCcw size={16} className={reissuing ? 'animate-spin' : ''} />
                {reissuing ? 'QR 코드 재발급 중...' : 'QR 코드 재발급'}
              </button>
              <button
                onClick={onClose}
                className="rounded-[20px] bg-slate-900 py-3.5 text-[14px] font-bold text-white"
              >
                닫기
              </button>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}
