import { useEffect, useState } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { X, Zap } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { useQrScanner } from '@/hooks/useQrScanner'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'
import type { VerifyResponse } from '@/types'

const ERROR_MESSAGES: Record<string, string> = {
  ENG_007: '이미 사용된 QR 코드예요',
  ENG_008: '유효하지 않은 QR 코드예요',
  ENG_009: '아직 시작되지 않았거나 종료된 플로깅이에요',
  ENG_012: '이미 참여 인증이 완료되었어요',
  ENG_015: '이미 만료된 플로깅이에요',
  ENG_016: '호스트가 QR 코드를 다시 발급해야 해요',
}

function extractQrToken(payload: string): string {
  // 1) URL payload (backend hostQrUrl: /api/v1/participations/verify?token=<raw>)
  try {
    const url = new URL(payload, window.location.origin)
    const t = url.searchParams.get('token')
    if (t && t.length > 0) return t
  } catch {
    // not a URL — fall through to JSON
  }
  // 2) JSON wrap ({"token":"..."}) — 구버전 호환
  try {
    const parsed = JSON.parse(payload)
    if (typeof parsed === 'object' && parsed !== null && 'token' in parsed) {
      const token = (parsed as { token?: unknown }).token
      if (typeof token === 'string' && token.length > 0) return token
    }
  } catch {
    // ignore
  }
  // 3) raw token 자체
  return payload
}

interface Props {
  open: boolean
  raidId: string
  onClose: () => void
  onSuccess: (result: VerifyResponse) => void
}

function getErrorCode(err: unknown): string {
  if (typeof err !== 'object' || err === null) return ''

  const maybeError = err as {
    code?: unknown
    response?: {
      data?: {
        code?: unknown
      }
    }
  }

  if (typeof maybeError.code === 'string') return maybeError.code
  if (typeof maybeError.response?.data?.code === 'string') return maybeError.response.data.code
  return ''
}

function isParticipationRequiredError(err: unknown) {
  return err instanceof Error && err.message === 'PARTICIPATION_REQUIRED'
}

export default function QrScannerSheet({ open, raidId, onClose, onSuccess }: Props) {
  const [status, setStatus] = useState<'idle' | 'scanning' | 'verifying' | 'error'>('idle')
  const [errorMsg, setErrorMsg] = useState('')
  const [cameraError, setCameraError] = useState('')
  const queryClient = useQueryClient()

  const handleScan = async (qrPayload: string) => {
    if (status === 'verifying') return
    setStatus('verifying')

    try {
      const cached = queryClient.getQueryData<ParticipationResponse>(['participation', String(raidId)])
      if (!cached) throw new Error('PARTICIPATION_REQUIRED')

      const qrToken = extractQrToken(qrPayload)
      const res = await participationApi.verify(cached.id, {
        qrToken,
      })

      onSuccess(res.data)
    } catch (err: unknown) {
      if (isParticipationRequiredError(err)) {
        setErrorMsg('먼저 참여 신청을 해주세요')
      } else {
        const code = getErrorCode(err)
        setErrorMsg(ERROR_MESSAGES[code] ?? '인증에 실패했어요. 다시 시도해주세요.')
      }

      setStatus('error')
      setTimeout(() => {
        setErrorMsg('')
        setStatus('scanning')
        scanner.start().catch(() => {})
      }, 2000)
    }
  }

  const scanner = useQrScanner({ onScan: handleScan })

  useEffect(() => {
    if (!open) {
      scanner.stop()
      setStatus('idle')
      setErrorMsg('')
      setCameraError('')
      return
    }

    setStatus('scanning')
    scanner.start().catch((err) => {
      setCameraError(
        err?.name === 'NotAllowedError'
          ? '카메라 권한을 허용해주세요'
          : '카메라를 시작할 수 없어요',
      )
      setStatus('error')
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 bg-black/80"
            onClick={onClose}
          />

          <motion.div
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 320, damping: 32 }}
            className="fixed bottom-0 left-0 right-0 z-50 overflow-hidden rounded-t-3xl bg-black"
            style={{ height: '88dvh' }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between px-5 pb-2 pt-4">
              <div className="absolute left-1/2 top-3 mx-auto h-1 w-9 -translate-x-1/2 rounded-full bg-white/20" />
              <p className="text-[15px] font-extrabold text-white">QR 인증</p>
              <button
                onClick={onClose}
                className="flex h-8 w-8 items-center justify-center rounded-full bg-white/10"
              >
                <X size={16} className="text-white" />
              </button>
            </div>

            <div className="relative flex flex-1 flex-col items-center">
              <video
                ref={scanner.videoRef}
                className="h-full w-full object-cover"
                style={{ height: 'calc(88dvh - 140px)' }}
                muted
                playsInline
                autoPlay
              />

              <div className="pointer-events-none absolute inset-0" style={{ height: 'calc(88dvh - 140px)' }}>
                <div className="absolute left-0 right-0 top-0 bg-black/55" style={{ height: 'calc(50% - 120px)' }} />
                <div className="absolute bottom-0 left-0 right-0 bg-black/55" style={{ height: 'calc(50% - 120px)' }} />
                <div className="absolute left-0 bg-black/55" style={{ top: 'calc(50% - 120px)', bottom: 'calc(50% - 120px)', width: 'calc(50% - 120px)' }} />
                <div className="absolute right-0 bg-black/55" style={{ top: 'calc(50% - 120px)', bottom: 'calc(50% - 120px)', width: 'calc(50% - 120px)' }} />

                <div
                  className="absolute"
                  style={{ top: 'calc(50% - 120px)', left: 'calc(50% - 120px)', width: 240, height: 240 }}
                >
                  <div className="absolute left-0 top-0 h-7 w-7 rounded-tl-lg border-l-[3px] border-t-[3px] border-white" />
                  <div className="absolute right-0 top-0 h-7 w-7 rounded-tr-lg border-r-[3px] border-t-[3px] border-white" />
                  <div className="absolute bottom-0 left-0 h-7 w-7 rounded-bl-lg border-b-[3px] border-l-[3px] border-white" />
                  <div className="absolute bottom-0 right-0 h-7 w-7 rounded-br-lg border-b-[3px] border-r-[3px] border-white" />

                  {status === 'scanning' && (
                    <motion.div
                      className="absolute left-2 right-2 h-[2px] rounded-full bg-primary-400"
                      style={{ boxShadow: '0 0 8px 2px rgba(29,158,117,0.7)' }}
                      animate={{ top: ['8%', '88%', '8%'] }}
                      transition={{ duration: 2, repeat: Infinity, ease: 'easeInOut' }}
                    />
                  )}

                  {status === 'verifying' && (
                    <div className="absolute inset-0 flex items-center justify-center">
                      <div className="h-10 w-10 animate-spin rounded-full border-[3px] border-white/30 border-t-white" />
                    </div>
                  )}

                  {status === 'error' && !cameraError && (
                    <motion.div
                      initial={{ scale: 0.8, opacity: 0 }}
                      animate={{ scale: 1, opacity: 1 }}
                      className="absolute inset-0 flex items-center justify-center"
                    >
                      <div className="flex h-12 w-12 items-center justify-center rounded-full bg-red-500/90">
                        <X size={24} className="text-white" />
                      </div>
                    </motion.div>
                  )}
                </div>
              </div>

              <AnimatePresence mode="wait">
                {(errorMsg || cameraError) && (
                  <motion.div
                    key="err"
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0 }}
                    className="absolute bottom-4 left-4 right-4 rounded-xl bg-red-500/90 px-4 py-3 text-center backdrop-blur"
                  >
                    <p className="text-[13px] font-bold text-white">{errorMsg || cameraError}</p>
                  </motion.div>
                )}
                {!errorMsg && !cameraError && (
                  <motion.div
                    key="hint"
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    exit={{ opacity: 0 }}
                    className="absolute bottom-4 left-4 right-4 text-center"
                  >
                    <p className="text-[12px] font-semibold text-white/60">호스트가 보여주는 QR 코드를 네모 안에 맞춰주세요</p>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            <div className="bg-black px-5 py-4">
              <button
                onClick={onClose}
                className="w-full rounded-xl bg-white/10 py-3.5 text-[14px] font-bold text-white"
              >
                취소
              </button>
            </div>

            <div className="absolute left-5 top-14 flex items-center gap-1.5">
              <Zap size={11} className="text-primary-400" />
              <span className="text-[11px] font-bold text-primary-400">실시간 스캔 중</span>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}
