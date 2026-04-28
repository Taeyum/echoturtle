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

  // 지도 초기화 (마운트 1회)
  useEffect(() => {
    if (!isKakaoKeySet()) { setError(true); return }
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
  }, [])

  // 히트맵 데이터 갱신 (points 변경 시)
  useEffect(() => {
    if (!ready || !mapRef.current) return

    // 기존 히트맵 제거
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

  // 에러 폴백 (API 키 없는 경우)
  if (error) {
    return (
      <div className={`relative ${className} bg-[#c8e6c4] overflow-hidden`}>
        <FallbackBlobs />
        <div className="absolute bottom-3 left-3 bg-white/95 backdrop-blur rounded-xl px-3 py-1.5 shadow-sm">
          <span className="text-[11px] font-bold text-gray-500">지도 키 미설정</span>
        </div>
      </div>
    )
  }

  return (
    <div className={`relative ${className} overflow-hidden`}>
      {/* 카카오 지도 컨테이너 */}
      <div ref={containerRef} className="w-full h-full" />

      {/* 로딩 */}
      {!ready && (
        <div className="absolute inset-0 bg-gray-100 flex items-center justify-center">
          <div className="flex flex-col items-center gap-2">
            <span className="text-[32px] animate-bounce">🐢</span>
            <p className="text-[11px] font-semibold text-gray-400">히트맵 로딩 중...</p>
          </div>
        </div>
      )}

      {/* 범례 */}
      {ready && (
        <>
          <div className="absolute bottom-3 left-3 bg-white/95 backdrop-blur rounded-xl px-3 py-1.5 shadow-sm pointer-events-none">
            <span className="text-[11px] font-bold text-gray-700">
              {points.length > 0 ? `수거 지점 ${points.length}곳` : '데이터 없음'}
            </span>
          </div>
          <div className="absolute bottom-3 right-3 bg-white/95 backdrop-blur rounded-xl px-3 py-1.5 flex gap-3 shadow-sm pointer-events-none">
            <span className="flex items-center gap-1 text-[10px] font-bold text-gray-600">
              <span className="w-2.5 h-2.5 rounded-full bg-red-500/80" />밀집
            </span>
            <span className="flex items-center gap-1 text-[10px] font-bold text-gray-600">
              <span className="w-2.5 h-2.5 rounded-full bg-amber-300/80" />낮음
            </span>
          </div>
        </>
      )}
    </div>
  )
}

// API 키 없을 때 가짜 블롭 (기존 UI 재사용)
function FallbackBlobs() {
  return (
    <>
      <div className="absolute inset-0 opacity-[0.07]" style={{
        backgroundImage: 'linear-gradient(rgba(0,0,0,.2) 1px,transparent 1px),linear-gradient(90deg,rgba(0,0,0,.2) 1px,transparent 1px)',
        backgroundSize: '32px 32px',
      }} />
      <div className="absolute w-[100px] h-[100px] rounded-full bg-red-500/40 blur-2xl" style={{ top: '8%', left: '8%' }} />
      <div className="absolute w-[70px] h-[70px] rounded-full bg-amber-400/40 blur-xl" style={{ top: '40%', left: '45%' }} />
      <div className="absolute w-[50px] h-[50px] rounded-full bg-amber-400/35 blur-xl" style={{ top: '8%', left: '55%' }} />
      <div className="absolute w-[40px] h-[40px] rounded-full bg-amber-300/30 blur-lg" style={{ top: '60%', left: '18%' }} />
      <div className="absolute left-0 right-0 h-[3px] bg-white/40 rounded-full" style={{ top: '40%' }} />
      <div className="absolute left-0 right-0 h-[3px] bg-white/40 rounded-full" style={{ top: '68%' }} />
      <div className="absolute top-0 bottom-0 w-[3px] bg-white/40 rounded-full" style={{ left: '30%' }} />
      <div className="absolute top-0 bottom-0 w-[3px] bg-white/40 rounded-full" style={{ left: '65%' }} />
    </>
  )
}
