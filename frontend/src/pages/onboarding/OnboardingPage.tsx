import { useState, useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { motion, AnimatePresence } from 'framer-motion'
import { ROUTES } from '@/constants/routes'
import TurtleScene from '@/components/onboarding/TurtleScene'
import backgroundGif from '@/assets/background.gif'
import backgroundPng from '@/assets/background.png'
import madTurtleImage from '@/assets/madturtle.png'

/* ─── slide data ─── */
const SLIDES = [
  {
    id: 1,
    scene: 'problem' as const,
    tag: '',
    bg: 'from-[#e8f4fc] to-[#f0f9ff]',
    accent: '#0ea5e9',
    title: '매년 14만 톤의\n쓰레기가 바다를 덮어요',
    caption: '해양 쓰레기는 생태계를 위협하고\n바다 생물의 생존을 어렵게 만들어요.',
    highlightColor: '#dc2626',
    highlight: '14만 톤',
  },
  {
    id: 2,
    scene: 'turtle' as const,
    tag: '',
    bg: 'from-[#e0f7fa] to-[#f0fdfa]',
    accent: '#0ea5e9',
    title: '바다거북은 쓰레기를\n먹이로 착각해요',
    caption: '비닐봉지를 해파리로, 플라스틱을 먹이로\n착각해 삼키는 바다거북이 매년 늘고 있어요.',
    highlight: '먹이로 착각',
  },
  {
    id: 3,
    scene: 'gif' as const,
    tag: '',
    bg: 'from-[#dcfce7] to-[#f0fdf4]',
    accent: '#16a34a',
    title: '거북이 로봇이\n대신 줍고 있어요',
    caption: '자율 수거 로봇 거북이가 해변을 누비며\n쓰레기를 수거하고 있어요.',
    highlight: '대신 줍고',
  },
  {
    id: 4,
    scene: 'handshake' as const,
    tag: '',
    bg: 'from-[#d1fae5] to-[#ecfdf5]',
    accent: '#22c55e',
    title: '클린업에 함께\n참여해 주세요',
    caption: '작은 참여가 모여\n큰 변화를 만들어요.',
    highlight: '함께',
  },
] as const

/* ─── counter hook ─── */
function useCountUp(target: number, duration = 2000, active = true) {
  const [value, setValue] = useState(0)
  const started = useRef(false)

  useEffect(() => {
    if (!active || started.current) return
    started.current = true
    const start = performance.now()
    const step = (now: number) => {
      const elapsed = now - start
      const progress = Math.min(elapsed / duration, 1)
      const eased = 1 - Math.pow(2, -10 * progress)
      setValue(Math.round(target * eased))
      if (progress < 1) requestAnimationFrame(step)
    }
    requestAnimationFrame(step)
  }, [target, duration, active])

  useEffect(() => {
    if (!active) {
      setValue(0)
      started.current = false
    }
  }, [active])

  return value
}

/* ─── text animation variants ─── */
const stagger = {
  hidden: {},
  visible: { transition: { staggerChildren: 0.12, delayChildren: 0.3 } },
}

const fadeUp = {
  hidden: { opacity: 0, y: 40, filter: 'blur(8px)' },
  visible: {
    opacity: 1,
    y: 0,
    filter: 'blur(0px)',
    transition: { duration: 0.7, ease: [0.25, 0.46, 0.45, 0.94] as const },
  },
}

const sceneSlide = {
  enter: (dir: number) => ({
    opacity: 0,
    x: dir > 0 ? 64 : -64,
    scale: 0.98,
  }),
  center: {
    opacity: 1,
    x: 0,
    scale: 1,
    transition: { duration: 0.55, ease: [0.25, 0.46, 0.45, 0.94] as const },
  },
  exit: (dir: number) => ({
    opacity: 0,
    x: dir > 0 ? -64 : 64,
    scale: 0.98,
    transition: { duration: 0.4, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

const textSlide = {
  enter: (dir: number) => ({
    opacity: 0,
    x: dir > 0 ? 28 : -28,
  }),
  center: {
    opacity: 1,
    x: 0,
    transition: { duration: 0.35, ease: [0.25, 0.46, 0.45, 0.94] as const },
  },
  exit: (dir: number) => ({
    opacity: 0,
    x: dir > 0 ? -28 : 28,
    transition: { duration: 0.25, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

/* ─── slide 4: handshake animation ─── */
function HandshakeVisual() {
  const [taps, setTaps] = useState<{ id: number; x: number; y: number }[]>([])
  const emojis = ['💚', '🌱', '✨', '🌊', '♻️', '💫', '🐢', '🎉', '🌿', '💪']

  function handleTap(e: React.MouseEvent | React.TouchEvent) {
    const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
    const clientX = 'touches' in e ? e.touches[0].clientX : e.clientX
    const clientY = 'touches' in e ? e.touches[0].clientY : e.clientY
    const x = clientX - rect.left
    const y = clientY - rect.top
    const id = Date.now()
    setTaps((prev) => [...prev, { id, x, y }])
    setTimeout(() => setTaps((prev) => prev.filter((t) => t.id !== id)), 1500)
  }

  return (
    <div
      className="w-full h-full flex items-center justify-center relative overflow-hidden"
      onMouseDown={handleTap}
      onTouchStart={handleTap}
    >
      {/* Handshake — pop in with bounce + pulse */}
      <motion.div
        className="absolute text-[160px] w-full text-center"
        style={{ top: '18%' }}
        initial={{ scale: 0, opacity: 0, rotate: -20 }}
        animate={{ scale: [0, 1.1, 1], opacity: 1, rotate: 0 }}
        transition={{
          scale: { times: [0, 0.6, 1], duration: 0.8, delay: 0.3 },
          opacity: { duration: 0.3, delay: 0.3 },
          rotate: { duration: 0.6, delay: 0.3 },
        }}
      >
        <motion.div
          animate={{ scale: [1, 1.06, 1] }}
          transition={{ delay: 2, duration: 2.5, repeat: Infinity, ease: 'easeInOut' }}
        >
          🤝
        </motion.div>
      </motion.div>

      {/* Glow behind */}
      <motion.div
        className="absolute left-1/2 -translate-x-1/2"
        style={{ top: '22%' }}
        initial={{ width: 0, height: 0, opacity: 0 }}
        animate={{ width: 200, height: 200, opacity: 0.4 }}
        transition={{ duration: 1, delay: 0.5, ease: 'easeOut' }}
      >
        <div className="w-full h-full rounded-full bg-green-300/40 blur-3xl" />
      </motion.div>

      {/* Initial sparkle burst */}
      {['💚', '🌱', '✨', '🌊', '♻️', '💫', '🐢', '🎉'].map((emoji, i) => {
        const angle = (i / 8) * Math.PI * 2
        const radius = 90 + i * 12
        return (
          <motion.span
            key={`init-${i}`}
            className="absolute text-2xl"
            style={{ top: '23%', left: '50%' }}
            initial={{ x: 0, y: 0, opacity: 0, scale: 0 }}
            animate={{
              x: Math.cos(angle) * radius,
              y: Math.sin(angle) * radius - 30,
              opacity: [0, 1, 1, 0],
              scale: [0, 1.3, 1, 0],
            }}
            transition={{ duration: 1.8, delay: 0.8 + i * 0.1, ease: 'easeOut' }}
          >
            {emoji}
          </motion.span>
        )
      })}

      {/* Tap-triggered particles */}
      {taps.map((tap) => (
        <div key={tap.id}>
          {Array.from({ length: 6 }).map((_, i) => {
            const angle = (i / 6) * Math.PI * 2 + Math.random() * 0.5
            const radius = 50 + Math.random() * 40
            return (
              <motion.span
                key={`${tap.id}-${i}`}
                className="absolute text-xl pointer-events-none"
                style={{ left: tap.x, top: tap.y }}
                initial={{ x: 0, y: 0, opacity: 1, scale: 0.5 }}
                animate={{
                  x: Math.cos(angle) * radius,
                  y: Math.sin(angle) * radius,
                  opacity: 0,
                  scale: [0.5, 1.2, 0],
                }}
                transition={{ duration: 1, ease: 'easeOut' }}
              >
                {emojis[(i + tap.id) % emojis.length]}
              </motion.span>
            )
          })}
          {/* Tap ripple */}
          <motion.div
            className="absolute rounded-full border-2 border-green-400/50 pointer-events-none"
            style={{ left: tap.x, top: tap.y, transform: 'translate(-50%, -50%)' }}
            initial={{ width: 0, height: 0, opacity: 0.6 }}
            animate={{ width: 120, height: 120, opacity: 0 }}
            transition={{ duration: 0.8, ease: 'easeOut' }}
          />
        </div>
      ))}

    </div>
  )
}

/* ─── slide 1: counter + rising wave ─── */
function WaveOverlay({ active }: { active: boolean }) {
  const count = useCountUp(140000, 2500, active)

  return (
    <div className="absolute inset-0 z-[5] pointer-events-none overflow-hidden">
      <div className="absolute inset-0 flex items-center justify-center -translate-y-12">
        <motion.div
          initial={{ scale: 0.5, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: 'spring', stiffness: 200, damping: 15, delay: 0.2 }}
          className="flex flex-col items-center"
        >
          <p className="text-[13px] font-extrabold text-white tracking-widest uppercase mb-2 drop-shadow-[0_2px_8px_rgba(0,0,0,0.55)]">
            매년 바다로 유입되는 쓰레기
          </p>
          <div className="flex items-baseline gap-1">
            <motion.span
              className="text-[64px] font-black tabular-nums leading-none drop-shadow-lg"
              style={{
                background: 'linear-gradient(135deg, #ff6b4a, #ef4444)',
                WebkitBackgroundClip: 'text',
                WebkitTextFillColor: 'transparent',
              }}
            >
              {count.toLocaleString()}
            </motion.span>
            <span className="text-2xl font-bold text-white/80 drop-shadow">톤</span>
          </div>
        </motion.div>
      </div>
    </div>
  )
}

/* ─── live counter badge ─── */
function LiveBadge({ active }: { active: boolean }) {
  const count = useCountUp(247, 2500, active)
  return (
    <motion.div
      initial={{ opacity: 0, x: 20 }}
      animate={{ opacity: 1, x: 0 }}
      transition={{ delay: 0.5, duration: 0.5 }}
    >
      <div className="backdrop-blur-xl bg-white/80 border border-gray-200 rounded-2xl px-4 py-2.5 flex items-center gap-2.5 shadow-card">
        <span className="relative flex h-2 w-2">
          <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-green-500 opacity-75" />
          <span className="relative inline-flex rounded-full h-2 w-2 bg-green-500" />
        </span>
        <div>
          <p className="text-[9px] font-bold text-gray-400 tracking-wider uppercase">
            오늘 수거량
          </p>
          <p className="text-lg font-extrabold text-gray-900 tabular-nums leading-tight">
            {count.toLocaleString()}
            <span className="text-[10px] font-semibold text-gray-400 ml-1">건</span>
          </p>
        </div>
      </div>
    </motion.div>
  )
}

/* ─── main page ─── */
export default function OnboardingPage() {
  const navigate = useNavigate()
  const [current, setCurrent] = useState(0)
  const [direction, setDirection] = useState(1)
  const [touchStart, setTouchStart] = useState<number | null>(null)

  const slide = SLIDES[current]
  const isLast = current === SLIDES.length - 1
  const isFirst = current === 0
  const needsHighContrast = current <= 2

  function go(dir: number) {
    const next = current + dir
    if (next < 0 || next >= SLIDES.length) return
    setDirection(dir)
    setCurrent(next)
  }

  function finish(path: string) {
    localStorage.setItem('onboarding_done', 'true')
    navigate(path, { replace: true })
  }

  // swipe
  function handleTouchStart(e: React.TouchEvent) {
    setTouchStart(e.touches[0].clientX)
  }
  function handleTouchEnd(e: React.TouchEvent) {
    if (touchStart === null) return
    const diff = touchStart - e.changedTouches[0].clientX
    if (Math.abs(diff) > 50) {
      if (diff > 0 && !isLast) go(1)
      if (diff < 0 && !isFirst) go(-1)
    }
    setTouchStart(null)
  }

  return (
    <div
      className={`relative h-full overflow-hidden transition-all duration-700 bg-gradient-to-b ${slide.bg}`}
      style={
        current === 0
          ? {
              backgroundImage: `url(${backgroundGif})`,
              backgroundSize: 'cover',
              backgroundPosition: 'center',
              backgroundRepeat: 'no-repeat',
            }
          : current === 1 || current === 2
            ? {
                backgroundImage: `url(${backgroundPng})`,
                backgroundSize: 'cover',
                backgroundPosition: 'center',
                backgroundRepeat: 'no-repeat',
              }
            : undefined
      }
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      {/* Scene — 3D or GIF */}
      <AnimatePresence mode="wait" custom={direction}>
        <motion.div
          key={slide.id + '-scene'}
          custom={direction}
          variants={sceneSlide}
          initial="enter"
          animate="center"
          exit="exit"
          className="absolute inset-0"
        >
          {current === 0 ? null : current === 1 ? (
            <div className="w-full h-full">
              <TurtleScene variant="turtle" transparentBg cleanOnly />
            </div>
          ) : slide.scene === 'handshake' ? (
            <HandshakeVisual />
          ) : slide.scene === 'gif' ? (
            <div className="w-full h-full flex items-center justify-center">
              <motion.img
                src={madTurtleImage}
                alt="거북이 로봇"
                className="max-w-[96%] max-h-[74%] object-contain -translate-y-12"
                initial={{ opacity: 0, scale: 0.7 }}
                animate={{ opacity: 1, scale: 1, y: [0, -6, 0] }}
                transition={{
                  opacity: { duration: 0.45 },
                  scale: { duration: 0.7, type: 'spring', stiffness: 150, damping: 12 },
                  y: { duration: 2.8, repeat: Infinity, ease: 'easeInOut' },
                }}
                style={{ filter: 'drop-shadow(0 16px 24px rgba(0,0,0,0.1))' }}
              />
            </div>
          ) : (
            <TurtleScene variant={slide.scene} />
          )}
        </motion.div>
      </AnimatePresence>

      {/* Slide 1 wave overlay */}
      <AnimatePresence>
        {current === 0 && <WaveOverlay active={current === 0} />}
      </AnimatePresence>

      {needsHighContrast && (
        <div className="absolute bottom-0 left-0 right-0 h-[58%] bg-gradient-to-t from-black/45 via-black/20 to-transparent pointer-events-none" />
      )}

      {/* Live badge — rendered inside text area now */}

      {/* Overlay UI */}
      <div className="absolute inset-0 flex flex-col pointer-events-none z-20">
        {/* Top bar */}
        <div className="flex items-center justify-between px-5 pt-5 pb-2 pointer-events-auto">
          <div className="flex-1 flex gap-1.5">
            {SLIDES.map((_, i) => (
              <div key={i} className="flex-1 h-[3px] rounded-full bg-black/10 overflow-hidden">
                <motion.div
                  className="h-full rounded-full"
                  initial={false}
                  animate={{
                    width: i < current ? '100%' : i === current ? '100%' : '0%',
                    backgroundColor: i <= current ? slide.accent : 'transparent',
                  }}
                  transition={{ duration: 0.5, ease: 'easeInOut' }}
                />
              </div>
            ))}
          </div>
          {!isLast && (
            <button
              onClick={() => finish(ROUTES.HOME)}
              className="ml-4 px-3 py-1.5 rounded-full text-[11px] font-extrabold text-white bg-black/35 border border-white/45 backdrop-blur-sm shadow-[0_4px_12px_rgba(0,0,0,0.35)] hover:bg-black/45 transition-colors"
            >
              건너뛰기
            </button>
          )}
        </div>

        {/* Spacer — pushes text to bottom */}
        <div className="flex-1" />

        {/* Text content */}
        <AnimatePresence mode="wait" custom={direction}>
          <motion.div
            key={slide.id + '-text'}
            custom={direction}
            variants={textSlide}
            initial="enter"
            animate="center"
            exit="exit"
            transition={{ duration: 0.25 }}
          >
            <motion.div
              variants={stagger}
              initial="hidden"
              animate="visible"
              exit={{ opacity: 0 }}
              className="px-6 pb-2 pointer-events-auto"
            >
              {slide.tag && (
                <motion.div variants={fadeUp} className="mb-3">
                  <span
                    className="inline-block px-3 py-1 rounded-full text-[11px] font-bold"
                    style={{
                      backgroundColor: `${slide.accent}15`,
                      color: slide.accent,
                      border: `1px solid ${slide.accent}25`,
                    }}
                  >
                    {slide.tag}
                  </span>
                </motion.div>
              )}

              <motion.div variants={fadeUp} className="flex items-end justify-between gap-3 mb-3">
              <h1
                className={`text-[28px] font-extrabold leading-tight whitespace-pre-line ${
                  needsHighContrast ? 'text-white drop-shadow-[0_3px_12px_rgba(0,0,0,0.5)]' : 'text-gray-900'
                }`}
              >
                  {slide.title.split(slide.highlight).map((part, i, arr) => (
                    <span key={i}>
                      {part}
                      {i < arr.length - 1 && (
                        <span style={{ color: 'highlightColor' in slide ? slide.highlightColor : slide.accent }}>{slide.highlight}</span>
                      )}
                    </span>
                  ))}
                </h1>
                {current === 2 && <LiveBadge active={current === 2} />}
              </motion.div>

              <motion.p
                variants={fadeUp}
                className={`text-[14px] font-medium leading-relaxed whitespace-pre-line ${
                  needsHighContrast ? 'text-white/90 drop-shadow-[0_2px_8px_rgba(0,0,0,0.45)]' : 'text-gray-400'
                }`}
              >
                {slide.caption}
              </motion.p>
            </motion.div>
          </motion.div>
        </AnimatePresence>

        {/* Bottom controls */}
        <div className="px-6 pb-8 pt-4 pointer-events-auto">
          {!isLast ? (
            <motion.button
              whileTap={{ scale: 0.97 }}
              whileHover={{ scale: 1.01 }}
              onClick={() => go(1)}
              className="w-full py-4 rounded-2xl text-[16px] font-bold transition-all duration-300"
              style={{
                background: `linear-gradient(135deg, ${slide.accent}, ${slide.accent}cc)`,
                color: 'white',
                boxShadow: `0 8px 32px ${slide.accent}40`,
              }}
            >
              다음
            </motion.button>
          ) : (
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              className="flex flex-col gap-3"
            >
              <motion.button
                initial={{ opacity: 0, y: 20 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: 0.3 }}
                whileTap={{ scale: 0.97 }}
                onClick={() => finish(ROUTES.RAID)}
                className="w-full py-4 rounded-2xl text-[16px] font-bold text-white"
                style={{
                  background: 'linear-gradient(135deg, #22c55e, #16a34a)',
                  boxShadow: '0 8px 32px rgba(34,197,94,0.4)',
                }}
              >
                클린업 참여하기
              </motion.button>
              <motion.button
                initial={{ opacity: 0, y: 20 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: 0.45 }}
                whileTap={{ scale: 0.97 }}
                onClick={() => finish(ROUTES.HOME)}
                className="w-full py-4 rounded-2xl text-[16px] font-bold text-gray-600 backdrop-blur-sm bg-white/70 border border-gray-200 hover:bg-white transition-colors shadow-sm"
              >
                거북이 현황 보기
              </motion.button>
            </motion.div>
          )}
        </div>
      </div>
    </div>
  )
}
