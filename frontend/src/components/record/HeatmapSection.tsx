import { useEffect, useRef, useState } from 'react'
import { loadKakaoVisualization, isKakaoKeySet } from '@/utils/kakaoMap'
import type { HeatmapPoint } from '@/types'

interface Props {
  center: { lat: number; lng: number }
  points: HeatmapPoint[]
  className?: string
}

export default function HeatmapSection({ center, points, className = 'h-[220px]' }: Props) {
  const containerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<any>(null)
  const heatmapRef = useRef<any>(null)

  const [ready, setReady] = useState(false)
  const [error, setError] = useState(false)

  useEffect(() => {
    if (!isKakaoKeySet()) {
      setError(true)
      return
    }
    loadKakaoVisualization()
      .then(() => {
        if (!containerRef.current || mapRef.current) return
        mapRef.current = new window.kakao.maps.Map(containerRef.current, {
          center: new window.kakao.maps.LatLng(center.lat, center.lng),
          level: 4,
          draggable: true,
          scrollwheel: false,
        })
        setReady(true)
      })
      .catch(() => setError(true))
  }, [center.lat, center.lng])

  useEffect(() => {
    if (!ready || !mapRef.current) return

    if (heatmapRef.current) {
      heatmapRef.current.setMap(null)
      heatmapRef.current = null
    }

    if (points.length === 0) return

    const data = points.map((p) => ({
      latlng: new window.kakao.maps.LatLng(p.lat, p.lng),
      weight: p.weight,
    }))

    heatmapRef.current = new window.kakao.maps.visualization.Heatmap(mapRef.current, {
      radius: 35,
      data,
    })
  }, [ready, points])

  if (error) {
    return (
      <div className={`relative overflow-hidden bg-[#c8e6c4] ${className}`}>
        <FallbackBlobs />
        <MapAtmosphere />
        <div className="absolute bottom-3 left-3 rounded-full bg-white/88 px-3 py-1.5 shadow-sm backdrop-blur-xl">
          <span className="text-[11px] font-black text-slate-500">지도 키 미설정</span>
        </div>
      </div>
    )
  }

  return (
    <div className={`relative overflow-hidden ${className}`}>
      <div ref={containerRef} className="h-full w-full" />
      <MapAtmosphere />

      {!ready && (
        <div className="absolute inset-0 flex items-center justify-center bg-slate-100/80 backdrop-blur-sm">
          <div className="rounded-2xl bg-white/78 px-4 py-3 text-center shadow-[0_12px_28px_rgba(15,23,42,0.08)]">
            <p className="text-[12px] font-black text-slate-500">히트맵을 불러오는 중</p>
          </div>
        </div>
      )}

      {ready && (
        <>
          <div className="pointer-events-none absolute bottom-3 left-3 rounded-full bg-white/88 px-3 py-1.5 shadow-sm backdrop-blur-xl">
            <span className="text-[11px] font-black text-slate-700">
              {points.length > 0 ? `수거 지점 ${points.length}곳` : '데이터 없음'}
            </span>
          </div>
          <div className="pointer-events-none absolute bottom-3 right-3 flex gap-2 rounded-full bg-white/88 px-3 py-1.5 shadow-sm backdrop-blur-xl">
            <span className="flex items-center gap-1 text-[10px] font-black text-slate-600">
              <span className="h-2.5 w-2.5 rounded-full bg-red-500/80" />
              밀집
            </span>
            <span className="flex items-center gap-1 text-[10px] font-black text-slate-600">
              <span className="h-2.5 w-2.5 rounded-full bg-amber-300/80" />
              낮음
            </span>
          </div>
        </>
      )}
    </div>
  )
}

function MapAtmosphere() {
  return (
    <>
      <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/10 via-transparent to-slate-900/10" />
      <div className="pointer-events-none absolute inset-x-[-12%] bottom-[-18px] h-20 rounded-[50%] bg-white/20 blur-xl" />
      <div
        className="pointer-events-none absolute inset-0 opacity-[0.08]"
        style={{
          backgroundImage:
            'radial-gradient(circle at 18% 24%, rgba(15,118,110,.35) 0 2px, transparent 2px), radial-gradient(circle at 72% 58%, rgba(14,165,233,.35) 0 2px, transparent 2px)',
          backgroundSize: '52px 52px',
        }}
      />
    </>
  )
}

function FallbackBlobs() {
  return (
    <>
      <div
        className="absolute inset-0 opacity-[0.07]"
        style={{
          backgroundImage:
            'linear-gradient(rgba(0,0,0,.2) 1px,transparent 1px),linear-gradient(90deg,rgba(0,0,0,.2) 1px,transparent 1px)',
          backgroundSize: '32px 32px',
        }}
      />
      <div className="absolute h-[100px] w-[100px] rounded-full bg-red-500/40 blur-2xl" style={{ top: '8%', left: '8%' }} />
      <div className="absolute h-[70px] w-[70px] rounded-full bg-amber-400/40 blur-xl" style={{ top: '40%', left: '45%' }} />
      <div className="absolute h-[50px] w-[50px] rounded-full bg-amber-400/35 blur-xl" style={{ top: '8%', left: '55%' }} />
      <div className="absolute h-[40px] w-[40px] rounded-full bg-amber-300/30 blur-lg" style={{ top: '60%', left: '18%' }} />
      <div className="absolute left-0 right-0 h-[3px] rounded-full bg-white/40" style={{ top: '40%' }} />
      <div className="absolute left-0 right-0 h-[3px] rounded-full bg-white/40" style={{ top: '68%' }} />
      <div className="absolute top-0 bottom-0 w-[3px] rounded-full bg-white/40" style={{ left: '30%' }} />
      <div className="absolute top-0 bottom-0 w-[3px] rounded-full bg-white/40" style={{ left: '65%' }} />
    </>
  )
}
