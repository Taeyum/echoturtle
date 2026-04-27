import { useEffect, useRef } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { useNavigate } from 'react-router-dom'
import { Share2 } from 'lucide-react'
import { buildRoute } from '@/constants/routes'
import type { VerifyResponse } from '@/types'

const PARTICLES = [
  { emoji: '⭐', x: -60, y: -80, delay: 0.0, size: 22 },
  { emoji: '✨', x: 60, y: -90, delay: 0.05, size: 18 },
  { emoji: '🌟', x: -90, y: -30, delay: 0.1, size: 20 },
  { emoji: '💚', x: 90, y: -35, delay: 0.05, size: 18 },
  { emoji: '🐢', x: -70, y: 50, delay: 0.15, size: 20 },
  { emoji: '🌊', x: 70, y: 55, delay: 0.1, size: 18 },
  { emoji: '♻️', x: 0, y: -100, delay: 0.0, size: 20 },
  { emoji: '🎉', x: -40, y: 80, delay: 0.2, size: 22 },
  { emoji: '🎊', x: 40, y: 85, delay: 0.15, size: 22 },
]

interface Props {
  open: boolean
  result: VerifyResponse | null
  isLoggedIn: boolean
  onClose: () => void
}

export default function QrCertModal({ open, result, onClose }: Props) {
  const navigate = useNavigate()
  const hasFired = useRef(false)

  useEffect(() => {
    if (open) hasFired.current = false
  }, [open])

  const handleShare = async () => {
    if (!result) return
    try {
      if (navigator.share) {
        await navigator.share({
          title: 'EchoTurtle 레이드 참여 인증!',
          text: '오늘 환경 지킴 캠페인에 참여했어요 🐢',
          url: window.location.origin + buildRoute.share(result.participationId),
        })
      } else {
        await navigator.clipboard.writeText(window.location.origin + buildRoute.share(result.participationId))
        alert('링크가 복사됐어요!')
      }
    } catch {
      // user cancelled share
    }
  }

  const handleSharePage = () => {
    if (!result) return
    onClose()
    navigate(buildRoute.share(result.participationId), {
      state: {
        pointsEarned: 0,
        isGuest: result.actorStateAtCreation === 'GUEST',
      },
    })
  }

  return (
    <AnimatePresence>
      {open && result && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 z-50 bg-black/60 backdrop-blur-sm"
            onClick={onClose}
          />

          <motion.div
            initial={{ scale: 0.75, opacity: 0, y: 40 }}
            animate={{ scale: 1, opacity: 1, y: 0 }}
            exit={{ scale: 0.85, opacity: 0, y: 20 }}
            transition={{ type: 'spring', stiffness: 380, damping: 28 }}
            className="fixed inset-0 z-50 flex items-center justify-center px-6 pointer-events-none"
          >
            <div
              className="pointer-events-auto relative w-full max-w-[340px] overflow-hidden rounded-3xl bg-white p-7 shadow-float"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="pointer-events-none absolute inset-0 overflow-hidden">
                <div className="absolute -right-10 -top-10 h-40 w-40 rounded-full bg-primary-50 opacity-60" />
                <div className="absolute -bottom-8 -left-8 h-32 w-32 rounded-full bg-mint-50 opacity-80" />
              </div>

              <div className="relative mb-6 flex items-center justify-center" style={{ height: 120 }}>
                {PARTICLES.map((p, i) => (
                  <motion.span
                    key={i}
                    className="absolute select-none"
                    style={{ fontSize: p.size }}
                    initial={{ x: 0, y: 0, opacity: 0, scale: 0 }}
                    animate={{ x: p.x, y: p.y, opacity: [0, 1, 1, 0], scale: [0, 1.2, 1, 0.6] }}
                    transition={{ duration: 1.2, delay: p.delay, ease: [0.2, 0.8, 0.4, 1] }}
                  />
                ))}

                <motion.div
                  animate={{ y: [0, -10, 0, -6, 0] }}
                  transition={{ duration: 1.6, repeat: 2, ease: 'easeInOut' }}
                  className="z-10 select-none text-[64px]"
                >
                  🐢
                </motion.div>
              </div>

              <div className="relative mb-6 text-center">
                <motion.p
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.3 }}
                  className="mb-2 text-[19px] font-extrabold leading-snug text-gray-900"
                >
                  참여 인증 완료!
                </motion.p>
                <motion.p
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.4 }}
                  className="text-[13px] font-semibold leading-relaxed text-gray-400"
                >
                  QR 인증이 완료됐어요.
                </motion.p>

                {result.actorStateAtCreation === 'GUEST' && (
                  <motion.div
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ delay: 0.5 }}
                    className="mt-3 rounded-xl bg-mint-50 px-4 py-2.5 text-[12px] font-bold text-turtle-eye"
                  >
                    로그인하면 포인트가 쌓여요 🐢
                  </motion.div>
                )}
              </div>

              <motion.div
                initial={{ opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: 0.5 }}
                className="relative space-y-2.5"
              >
                <button
                  onClick={handleSharePage}
                  className="w-full rounded-xl bg-primary-500 py-3.5 text-[14px] font-extrabold text-white shadow-sm transition-transform active:scale-[0.97]"
                >
                  🌐 공유 페이지 보기
                </button>

                <button
                  onClick={handleShare}
                  className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-mint-50 py-3 text-[13px] font-bold text-turtle-eye transition-transform active:scale-[0.97]"
                >
                  <Share2 size={15} />
                  공유하기
                </button>

                <button
                  onClick={onClose}
                  className="w-full rounded-xl bg-gray-100 py-3 text-[13px] font-bold text-gray-500 transition-transform active:scale-[0.97]"
                >
                  닫기
                </button>
              </motion.div>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}
