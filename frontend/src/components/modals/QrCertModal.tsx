import { useEffect, useRef } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { useNavigate } from 'react-router-dom'
import { Share2 } from 'lucide-react'
import { buildRoute } from '@/constants/routes'
import type { VerifyResponse } from '@/types'

const PARTICLES = [
  { emoji: '⭐', x: -60, y: -80, delay: 0.0, size: 22 },
  { emoji: '✨', x:  60, y: -90, delay: 0.05, size: 18 },
  { emoji: '🌟', x: -90, y: -30, delay: 0.1,  size: 20 },
  { emoji: '💚', x:  90, y: -35, delay: 0.05, size: 18 },
  { emoji: '🐢', x: -70, y:  50, delay: 0.15, size: 20 },
  { emoji: '🌊', x:  70, y:  55, delay: 0.1,  size: 18 },
  { emoji: '♻️', x:   0, y: -100, delay: 0.0, size: 20 },
  { emoji: '🎉', x: -40, y:  80, delay: 0.2,  size: 22 },
  { emoji: '🎊', x:  40, y:  85, delay: 0.15, size: 22 },
  { emoji: '⭐', x: -100, y: 10, delay: 0.25, size: 16 },
  { emoji: '✨', x:  100, y: 15, delay: 0.2,  size: 16 },
  { emoji: '💫', x: -50, y: -65, delay: 0.3,  size: 18 },
  { emoji: '🌿', x:  50, y: -70, delay: 0.25, size: 16 },
  { emoji: '🐢', x:   5, y:  95, delay: 0.35, size: 18 },
]

interface Props {
  open: boolean
  result: VerifyResponse | null
  isLoggedIn: boolean
  onClose: () => void
}

export default function QrCertModal({ open, result, isLoggedIn, onClose }: Props) {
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
          url: window.location.origin + buildRoute.share(result.raidId),
        })
      } else {
        await navigator.clipboard.writeText(window.location.origin + buildRoute.share(result.raidId))
        alert('링크가 복사됐어요!')
      }
    } catch {
      // user cancelled share
    }
  }

  const handleSharePage = () => {
    if (!result) return
    onClose()
    navigate(buildRoute.share(result.raidId), {
      state: { pointsEarned: result.pointsEarned, isGuest: result.isGuest },
    })
  }

  return (
    <AnimatePresence>
      {open && result && (
        <>
          {/* backdrop */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 bg-black/60 z-50 backdrop-blur-sm"
            onClick={onClose}
          />

          {/* card */}
          <motion.div
            initial={{ scale: 0.75, opacity: 0, y: 40 }}
            animate={{ scale: 1, opacity: 1, y: 0 }}
            exit={{ scale: 0.85, opacity: 0, y: 20 }}
            transition={{ type: 'spring', stiffness: 380, damping: 28 }}
            className="fixed inset-0 flex items-center justify-center z-50 px-6 pointer-events-none"
          >
            <div
              className="w-full max-w-[340px] bg-white rounded-3xl p-7 shadow-float pointer-events-auto relative overflow-hidden"
              onClick={(e) => e.stopPropagation()}
            >
              {/* bg deco */}
              <div className="absolute inset-0 pointer-events-none overflow-hidden">
                <div className="absolute -top-10 -right-10 w-40 h-40 rounded-full bg-primary-50 opacity-60" />
                <div className="absolute -bottom-8 -left-8 w-32 h-32 rounded-full bg-mint-50 opacity-80" />
              </div>

              {/* particle burst */}
              <div className="relative flex justify-center items-center mb-6" style={{ height: 120 }}>
                {PARTICLES.map((p, i) => (
                  <motion.span
                    key={i}
                    className="absolute select-none"
                    style={{ fontSize: p.size }}
                    initial={{ x: 0, y: 0, opacity: 0, scale: 0 }}
                    animate={{ x: p.x, y: p.y, opacity: [0, 1, 1, 0], scale: [0, 1.2, 1, 0.6] }}
                    transition={{
                      duration: 1.2,
                      delay: p.delay,
                      ease: [0.2, 0.8, 0.4, 1],
                    }}
                  />
                ))}

                {/* turtle */}
                <motion.div
                  animate={{ y: [0, -10, 0, -6, 0] }}
                  transition={{ duration: 1.6, repeat: 2, ease: 'easeInOut' }}
                  className="text-[64px] z-10 select-none"
                >
                  🐢
                </motion.div>

                {/* points badge */}
                {(isLoggedIn || !result.isGuest) && (
                  <motion.div
                    initial={{ scale: 0, opacity: 0, y: -10 }}
                    animate={{ scale: 1, opacity: 1, y: 0 }}
                    transition={{ delay: 0.4, type: 'spring', stiffness: 400 }}
                    className="absolute top-0 right-0 bg-primary-500 text-white text-[13px] font-extrabold px-3 py-1.5 rounded-full shadow-sm"
                  >
                    +{result.pointsEarned}점 🎉
                  </motion.div>
                )}
              </div>

              {/* text */}
              <div className="text-center mb-6 relative">
                <motion.p
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.3 }}
                  className="text-[19px] font-extrabold text-gray-900 leading-snug mb-2"
                >
                  참여 인증 완료!
                </motion.p>
                <motion.p
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.4 }}
                  className="text-[13px] font-semibold text-gray-400 leading-relaxed"
                >
                  {result.message}
                </motion.p>

                {/* guest 로그인 유도 */}
                {result.isGuest && (
                  <motion.div
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ delay: 0.5 }}
                    className="mt-3 bg-mint-50 rounded-xl px-4 py-2.5 text-[12px] font-bold text-turtle-eye"
                  >
                    로그인하면 포인트가 쌓여요 🐢
                  </motion.div>
                )}
              </div>

              {/* buttons */}
              <motion.div
                initial={{ opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: 0.5 }}
                className="space-y-2.5 relative"
              >
                <button
                  onClick={handleSharePage}
                  className="w-full py-3.5 rounded-xl bg-primary-500 text-white text-[14px] font-extrabold shadow-sm active:scale-[0.97] transition-transform"
                >
                  🌐 공유 페이지 보기
                </button>

                <button
                  onClick={handleShare}
                  className="w-full py-3 rounded-xl bg-mint-50 text-turtle-eye text-[13px] font-bold flex items-center justify-center gap-1.5 active:scale-[0.97] transition-transform"
                >
                  <Share2 size={15} />
                  공유하기
                </button>

                <button
                  onClick={onClose}
                  className="w-full py-3 rounded-xl bg-gray-100 text-gray-500 text-[13px] font-bold active:scale-[0.97] transition-transform"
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

