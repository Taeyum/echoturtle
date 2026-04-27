import { useEffect, useState } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { X, Zap } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { useQrScanner } from '@/hooks/useQrScanner'
import { participationApi } from '@/api/participation'
import type { ParticipationResponse } from '@/types/participation'
import type { VerifyResponse, RaidType } from '@/types'

const ERROR_MESSAGES: Record<string, string> = {
  RAID_QR_INVALID:       '유효하지 않은 QR코드예요',
  RAID_QR_EXPIRED:       '만료된 QR코드예요',
  RAID_APPLY_REQUIRED:   '먼저 참여 신청을 해주세요',
  RAID_ALREADY_VERIFIED: '이미 인증이 완료된 레이드예요',
  RAID_NOT_ACTIVE:       '현재 진행 중인 레이드가 아니에요',
}

// QR payload 가 JSON ({ token: '...' }) 인지 raw string 인지 구분해서 token 만 추출
function extractQrToken(payload: string): string {
  try {
    const parsed = JSON.parse(payload)
    if (typeof parsed === 'object' && parsed !== null && 'token' in parsed) {
      const t = (parsed as { token?: unknown }).token
      if (typeof t === 'string' && t.length > 0) return t
    }
  } catch {
    // not JSON, fall through to raw string
  }
  return payload
}

interface Props {
  open: boolean
  raidId: string
  raidType: RaidType
  onClose: () => void
  onSuccess: (result: VerifyResponse) => void
}

export default function QrScannerSheet({ open, raidId, raidType, onClose, onSuccess }: Props) {
  const [status, setStatus] = useState<'idle' | 'scanning' | 'verifying' | 'error'>('idle')
  const [errorMsg, setErrorMsg] = useState('')
  const [cameraError, setCameraError] = useState('')
  const queryClient = useQueryClient()

  const handleScan = async (qrPayload: string) => {
    if (status === 'verifying') return
    setStatus('verifying')
    try {
      const cached = queryClient.getQueryData<ParticipationResponse>(['participation', String(raidId)])
      if (!cached) {
        throw new Error('PARTICIPATION_REQUIRED')
      }
      const qrToken = extractQrToken(qrPayload)
      const res = await participationApi.verify(cached.id, {
        qrToken,
        verifiedAt: new Date().toISOString(),
      })
      // 기존 onSuccess 시그니처 (VerifyResponse) 를 유지하기 위해 어댑팅
      onSuccess({
        raidId: String(res.data.raidId),
        raidType,
        myStatus: 'verified',
        verifiedAt: res.data.verifiedAt ?? new Date().toISOString(),
        pointsEarned: 0,
        totalPoints: 0,
        isGuest: false,
        message: '인증 완료',
      })
    } catch (err: any) {
      if (err?.message === 'PARTICIPATION_REQUIRED') {
        setErrorMsg(ERROR_MESSAGES.RAID_APPLY_REQUIRED)
      } else {
        const code = err?.code ?? err?.response?.data?.code ?? ''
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
      setCameraError(err?.name === 'NotAllowedError'
        ? '카메라 권한을 허용해주세요'
        : '카메라를 시작할 수 없어요')
      setStatus('error')
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  return (
    <AnimatePresence>
      {open && (
        <>
          {/* backdrop */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 bg-black/80 z-50"
            onClick={onClose}
          />

          {/* sheet */}
          <motion.div
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 320, damping: 32 }}
            className="fixed bottom-0 left-0 right-0 z-50 bg-black rounded-t-3xl overflow-hidden"
            style={{ height: '88dvh' }}
            onClick={(e) => e.stopPropagation()}
          >
            {/* handle + header */}
            <div className="flex items-center justify-between px-5 pt-4 pb-2">
              <div className="w-9 h-1 rounded-full bg-white/20 mx-auto absolute left-1/2 -translate-x-1/2 top-3" />
              <p className="text-[15px] font-extrabold text-white">QR 인증</p>
              <button
                onClick={onClose}
                className="w-8 h-8 rounded-full bg-white/10 flex items-center justify-center"
              >
                <X size={16} className="text-white" />
              </button>
            </div>

            {/* camera area */}
            <div className="relative flex-1 flex flex-col items-center">
              {/* video */}
              <video
                ref={scanner.videoRef}
                className="w-full h-full object-cover"
                style={{ height: 'calc(88dvh - 140px)' }}
                muted
                playsInline
                autoPlay
              />

              {/* dark overlay with cutout */}
              <div className="absolute inset-0 pointer-events-none" style={{ height: 'calc(88dvh - 140px)' }}>
                {/* top */}
                <div className="absolute top-0 left-0 right-0 bg-black/55" style={{ height: 'calc(50% - 120px)' }} />
                {/* bottom */}
                <div className="absolute bottom-0 left-0 right-0 bg-black/55" style={{ height: 'calc(50% - 120px)' }} />
                {/* left */}
                <div className="absolute left-0 bg-black/55" style={{ top: 'calc(50% - 120px)', bottom: 'calc(50% - 120px)', width: 'calc(50% - 120px)' }} />
                {/* right */}
                <div className="absolute right-0 bg-black/55" style={{ top: 'calc(50% - 120px)', bottom: 'calc(50% - 120px)', width: 'calc(50% - 120px)' }} />

                {/* viewfinder corners */}
                <div className="absolute" style={{
                  top: 'calc(50% - 120px)', left: 'calc(50% - 120px)',
                  width: 240, height: 240,
                }}>
                  {/* TL */}
                  <div className="absolute top-0 left-0 w-7 h-7 border-t-[3px] border-l-[3px] border-white rounded-tl-lg" />
                  {/* TR */}
                  <div className="absolute top-0 right-0 w-7 h-7 border-t-[3px] border-r-[3px] border-white rounded-tr-lg" />
                  {/* BL */}
                  <div className="absolute bottom-0 left-0 w-7 h-7 border-b-[3px] border-l-[3px] border-white rounded-bl-lg" />
                  {/* BR */}
                  <div className="absolute bottom-0 right-0 w-7 h-7 border-b-[3px] border-r-[3px] border-white rounded-br-lg" />

                  {/* scanning line */}
                  {status === 'scanning' && (
                    <motion.div
                      className="absolute left-2 right-2 h-[2px] rounded-full bg-primary-400"
                      style={{ boxShadow: '0 0 8px 2px rgba(29,158,117,0.7)' }}
                      animate={{ top: ['8%', '88%', '8%'] }}
                      transition={{ duration: 2, repeat: Infinity, ease: 'easeInOut' }}
                    />
                  )}

                  {/* verifying overlay */}
                  {status === 'verifying' && (
                    <div className="absolute inset-0 flex items-center justify-center">
                      <div className="w-10 h-10 border-[3px] border-white/30 border-t-white rounded-full animate-spin" />
                    </div>
                  )}

                  {/* error overlay */}
                  {status === 'error' && !cameraError && (
                    <motion.div
                      initial={{ scale: 0.8, opacity: 0 }}
                      animate={{ scale: 1, opacity: 1 }}
                      className="absolute inset-0 flex items-center justify-center"
                    >
                      <div className="w-12 h-12 rounded-full bg-red-500/90 flex items-center justify-center">
                        <X size={24} className="text-white" />
                      </div>
                    </motion.div>
                  )}
                </div>
              </div>

              {/* error / hint text */}
              <AnimatePresence mode="wait">
                {(errorMsg || cameraError) && (
                  <motion.div
                    key="err"
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0 }}
                    className="absolute bottom-4 left-4 right-4 bg-red-500/90 backdrop-blur rounded-xl px-4 py-3 text-center"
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
                    <p className="text-[12px] font-semibold text-white/60">
                      거북이 로봇의 QR코드를 네모 안에 맞춰주세요
                    </p>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            {/* bottom button */}
            <div className="px-5 py-4 bg-black">
              <button
                onClick={onClose}
                className="w-full py-3.5 rounded-xl bg-white/10 text-white text-[14px] font-bold"
              >
                취소
              </button>
            </div>

            {/* LIVE indicator */}
            <div className="absolute top-14 left-5 flex items-center gap-1.5">
              <Zap size={11} className="text-primary-400" />
              <span className="text-[11px] font-bold text-primary-400">실시간 스캔 중</span>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}
