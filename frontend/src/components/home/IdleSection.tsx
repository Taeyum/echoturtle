import { useEffect, useRef, useState, type TouchEvent } from 'react'
import { MapPin } from 'lucide-react'
import beachImpactImage from '@/assets/homepage.png'
import beachTrashImage from '@/assets/homepage2.png'
import participantsImage from '@/assets/homepage3.png'
import { formatCount } from '@/utils/format'

interface IdleSectionProps {
  collectedCount: number
  participantCount: number
}

const BEACH_KM_PER_TRASH = 0.00015
const FIRST_PAGE_POINT = { left: 38.5, top: 79 }
const SECOND_PAGE_POINT = { left: 51.5, top: 85 }
const THIRD_PAGE_POINT = { left: 51.5, top: 85 }

const titleClass = 'text-[26px] font-black leading-[1.15] tracking-[-0.02em] text-slate-950'
const valueClass = 'mt-3 font-black leading-none'
const titleStyle = {
  color: '#020617',
}
const valueStyle = {
  fontSize: '88px',
  fontWeight: 900,
  letterSpacing: '-0.055em',
  lineHeight: 1,
}
const unitStyle = {
  fontSize: '38px',
  letterSpacing: '-0.02em',
}

function formatKm(km: number) {
  if (km < 1) return `${Math.round(km * 1000)}m`
  return `${km.toFixed(km >= 10 ? 0 : 1)}km`
}

export default function IdleSection({ collectedCount, participantCount }: IdleSectionProps) {
  const touchStartX = useRef<number | null>(null)
  const [page, setPage] = useState(0)
  const cleanedKm = Math.max(collectedCount * BEACH_KM_PER_TRASH, 0.1)

  useEffect(() => {
    const timer = window.setInterval(() => {
      setPage((current) => (current === 2 ? 0 : current + 1))
    }, 5000)

    return () => window.clearInterval(timer)
  }, [])

  function handleTouchStart(event: TouchEvent<HTMLDivElement>) {
    touchStartX.current = event.touches[0]?.clientX ?? null
  }

  function handleTouchEnd(event: TouchEvent<HTMLDivElement>) {
    if (touchStartX.current == null) return
    const endX = event.changedTouches[0]?.clientX ?? touchStartX.current
    const deltaX = endX - touchStartX.current
    touchStartX.current = null

    if (Math.abs(deltaX) < 36) return
    setPage((current) => {
      if (deltaX < 0) return current === 2 ? 0 : current + 1
      return current === 0 ? 2 : current - 1
    })
  }

  return (
    <section className="mx-5">
      <div className="relative w-full overflow-hidden rounded-[30px] border border-white/70 bg-sky-50 shadow-[0_18px_45px_rgba(14,116,144,0.12)]">
        <div
          className="flex items-center gap-1.5"
          style={{
            position: 'absolute',
            top: '12px',
            left: '50%',
            transform: 'translateX(-50%)',
            zIndex: 200,
            padding: '5px 7px',
            borderRadius: '999px',
            background: 'rgba(15, 23, 42, 0.22)',
            boxShadow: '0 4px 12px rgba(15, 23, 42, 0.16)',
          }}
          aria-label={`${page + 1} / 3`}
        >
          {[0, 1, 2].map((index) => (
            <span
              key={index}
              className="h-2 rounded-full transition-all duration-300"
              style={{
                width: page === index ? '20px' : '8px',
                background: page === index ? '#ffffff' : 'rgba(255, 255, 255, 0.55)',
                outline: '1px solid rgba(15, 23, 42, 0.18)',
              }}
            />
          ))}
        </div>
        <div
          className="transition-transform duration-500 ease-out"
          style={{
            display: 'flex',
            flexWrap: 'nowrap',
            transform: `translateX(-${page * 100}%)`,
            touchAction: 'pan-y',
            width: '100%',
          }}
          onTouchStart={handleTouchStart}
          onTouchEnd={handleTouchEnd}
        >
          <div className="relative isolate w-full" style={{ flex: '0 0 100%' }}>
            <img
              src={beachImpactImage}
              alt="깨끗해진 해변"
              className="relative z-0 block h-auto w-full"
            />

            <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/54 via-white/8 to-white/16" style={{ zIndex: 1 }} />

            <div
              className="px-5 text-center"
              style={{ position: 'absolute', left: 0, right: 0, top: '9%', zIndex: 100 }}
            >
              <h3 className={titleClass} style={titleStyle}>
                우리가 깨끗하게 만든 해변
              </h3>
              <div className={valueClass} style={{ ...valueStyle, color: '#075985' }}>
                {formatKm(cleanedKm)}
              </div>
            </div>

            <div
              className="absolute z-30 -translate-x-1/2 -translate-y-1/2"
              style={{ left: `${FIRST_PAGE_POINT.left}%`, top: `${FIRST_PAGE_POINT.top}%` }}
            >
              <div className="relative">
                <div className="animate-bounce text-red-600 drop-shadow-[0_12px_22px_rgba(127,29,29,0.34)] [filter:drop-shadow(0_0_5px_rgba(255,255,255,0.95))]">
                  <MapPin size={38} strokeWidth={3} fill="currentColor" />
                </div>
                <div className="absolute left-[42px] top-1/2 w-max -translate-y-1/2 px-1 py-1 text-[11px] font-black text-red-600 drop-shadow-[0_1px_2px_rgba(255,255,255,0.95)]">
                  현재 {formatKm(cleanedKm)}
                </div>
              </div>
            </div>
          </div>

          <div className="relative isolate w-full" style={{ flex: '0 0 100%' }}>
            <img
              src={beachTrashImage}
              alt="바다로 가기 전 멈춘 쓰레기"
              className="relative z-0 block h-auto w-full"
            />

            <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/58 via-white/14 to-white/20" style={{ zIndex: 1 }} />

            <div
              className="px-5 text-center"
              style={{ position: 'absolute', left: 0, right: 0, top: '9%', zIndex: 100 }}
            >
              <h3 className={titleClass} style={{ ...titleStyle, color: '#ffffff' }}>
                바다로 가기 전 멈춘 쓰레기
              </h3>
              <div className={valueClass} style={{ ...valueStyle, color: '#ffffff' }}>
                {formatCount(collectedCount)} <span className="align-baseline" style={unitStyle}>건</span>
              </div>
            </div>

            <div
              className="absolute z-30 -translate-x-1/2 -translate-y-1/2"
              style={{ left: `${SECOND_PAGE_POINT.left}%`, top: `${SECOND_PAGE_POINT.top}%` }}
            >
              <div className="relative">
                <div className="animate-bounce text-red-600 drop-shadow-[0_12px_22px_rgba(127,29,29,0.34)] [filter:drop-shadow(0_0_5px_rgba(255,255,255,0.95))]">
                  <MapPin size={38} strokeWidth={3} fill="currentColor" />
                </div>
                <div className="absolute left-[42px] top-1/2 w-max -translate-y-1/2 px-1 py-1 text-[11px] font-black text-red-600 drop-shadow-[0_1px_2px_rgba(255,255,255,0.95)]">
                  현재 {formatCount(collectedCount)}건
                </div>
              </div>
            </div>
          </div>

          <div className="relative isolate w-full" style={{ flex: '0 0 100%' }}>
            <img
              src={participantsImage}
              alt="함께한 사람들"
              className="relative z-0 block h-auto w-full"
            />

            <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/58 via-white/14 to-white/22" style={{ zIndex: 1 }} />

            <div
              className="px-5 text-center"
              style={{ position: 'absolute', left: 0, right: 0, top: '9%', zIndex: 100 }}
            >
              <h3 className={titleClass} style={{ ...titleStyle, color: '#ffffff' }}>
                함께한 사람들
              </h3>
              <div className={valueClass} style={{ ...valueStyle, color: '#ffffff' }}>
                {formatCount(participantCount)} <span className="align-baseline" style={unitStyle}>명</span>
              </div>
            </div>

            <div
              className="absolute z-30 -translate-x-1/2 -translate-y-1/2"
              style={{ left: `${THIRD_PAGE_POINT.left}%`, top: `${THIRD_PAGE_POINT.top}%` }}
            >
              <div className="relative">
                <div className="animate-bounce text-red-600 drop-shadow-[0_12px_22px_rgba(127,29,29,0.34)] [filter:drop-shadow(0_0_5px_rgba(255,255,255,0.95))]">
                  <MapPin size={38} strokeWidth={3} fill="currentColor" />
                </div>
                <div className="absolute left-[42px] top-1/2 w-max -translate-y-1/2 px-1 py-1 text-[11px] font-black text-red-600 drop-shadow-[0_1px_2px_rgba(255,255,255,0.95)]">
                  현재 {formatCount(participantCount)}명
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}
