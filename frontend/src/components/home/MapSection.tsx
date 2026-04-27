import { useEffect, useRef, useState, useCallback } from 'react'
import { RefreshCw } from 'lucide-react'
import { loadKakaoMapSDK, isKakaoKeySet } from '@/utils/kakaoMap'
import type { TurtleRobot } from '@/types'

function turtleOverlayHtml(t: TurtleRobot, index: number) {
  const isMom = index === 0
  const color = isMom ? '#0F6E56' : '#0EA5E9'
  const emoji = isMom ? '🐢' : '🐣'
  return `
    <div style="display:flex;flex-direction:column;align-items:center;gap:3px;transform:translateX(-50%)">
      <div style="
        width:40px;height:40px;border-radius:50%;
        background:${color}22;border:2.5px solid ${color};
        display:flex;align-items:center;justify-content:center;
        font-size:18px;box-shadow:0 2px 8px ${color}55;
      ">${emoji}</div>
      <div style="
        background:${color};color:#fff;
        font-size:10px;font-weight:700;
        padding:2px 8px;border-radius:99px;
        white-space:nowrap;box-shadow:0 1px 4px rgba(0,0,0,.18);
      ">${t.name}</div>
    </div>
  `
}

const MY_LOCATION_HTML = `
  <div style="display:flex;flex-direction:column;align-items:center;gap:3px;transform:translateX(-50%)">
    <div style="
      width:14px;height:14px;border-radius:50%;
      background:#3B82F6;border:2.5px solid #fff;
      box-shadow:0 0 0 6px #3B82F622,0 2px 8px #3B82F688;
    "></div>
    <div style="
      background:#3B82F6;color:#fff;
      font-size:9px;font-weight:700;
      padding:1px 6px;border-radius:99px;
    ">내 위치</div>
  </div>
`

interface Props {
  turtles: TurtleRobot[]
}

export default function MapSection({ turtles }: Props) {
  const containerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<any>(null)
  const overlaysRef = useRef<any[]>([])
  const myOverlayRef = useRef<any>(null)

  const [mapReady, setMapReady] = useState(false)
  const [loadError, setLoadError] = useState(false)
  const [locLoading, setLocLoading] = useState(false)

  useEffect(() => {
    if (!isKakaoKeySet()) {
      setLoadError(true)
      return
    }
    loadKakaoMapSDK()
      .then(() => {
        if (!containerRef.current || mapRef.current) return
        const defaultCenter = turtles[0]
          ? new window.kakao.maps.LatLng(turtles[0].lat, turtles[0].lng)
          : new window.kakao.maps.LatLng(35.1531, 129.1185)
        mapRef.current = new window.kakao.maps.Map(containerRef.current, {
          center: defaultCenter,
          level: 4,
        })
        setMapReady(true)
      })
      .catch(() => setLoadError(true))
  }, [])

  // 거북이 마커 갱신
  useEffect(() => {
    if (!mapReady || !mapRef.current) return

    overlaysRef.current.forEach((o) => o.setMap(null))
    overlaysRef.current = []

    turtles.forEach((t, index) => {
      const overlay = new window.kakao.maps.CustomOverlay({
        position: new window.kakao.maps.LatLng(t.lat, t.lng),
        content: turtleOverlayHtml(t, index),
        yAnchor: 1,
      })
      overlay.setMap(mapRef.current)
      overlaysRef.current.push(overlay)
    })
  }, [mapReady, turtles])

  const handleMyLocation = useCallback(() => {
    if (!navigator.geolocation || !mapRef.current) return
    setLocLoading(true)
    navigator.geolocation.getCurrentPosition(
      (p) => {
        const latlng = new window.kakao.maps.LatLng(p.coords.latitude, p.coords.longitude)
        if (myOverlayRef.current) {
          myOverlayRef.current.setPosition(latlng)
        } else {
          myOverlayRef.current = new window.kakao.maps.CustomOverlay({
            position: latlng,
            content: MY_LOCATION_HTML,
            yAnchor: 1,
          })
          myOverlayRef.current.setMap(mapRef.current)
        }
        mapRef.current.setCenter(latlng)
        setLocLoading(false)
      },
      () => setLocLoading(false),
      { enableHighAccuracy: true, timeout: 6000 },
    )
  }, [])

  if (loadError) {
    return (
      <div className="mx-4 relative h-[236px] rounded-[28px] border border-white/45 bg-gradient-to-br from-mint-50/95 via-white/65 to-ocean-50/95 backdrop-blur-md shadow-[0_20px_50px_rgba(15,118,110,0.12)] flex items-center justify-center flex-shrink-0 overflow-hidden">
        <p className="text-[12px] font-semibold text-gray-400">
          지도를 불러올 수 없어요 (.env에 VITE_KAKAO_MAP_KEY 확인)
        </p>
      </div>
    )
  }

  return (
    <div className="mx-4 relative h-[236px] flex-shrink-0 overflow-hidden rounded-[28px] border border-white/45 bg-white/50 backdrop-blur-md shadow-[0_24px_60px_rgba(14,165,233,0.12)]">
      <div className="pointer-events-none absolute inset-x-0 top-0 z-[1] h-16 bg-gradient-to-b from-white/28 to-transparent" />
      <div ref={containerRef} className="w-full h-full" />

      {/* 내 위치 버튼 */}
      <button
        onClick={handleMyLocation}
        disabled={locLoading || !mapReady}
        className="absolute bottom-3 left-3 flex items-center gap-1.5 px-3 py-1.5 rounded-full border border-white/55 bg-white/82 backdrop-blur-md text-[11px] font-bold text-gray-700 shadow-[0_10px_24px_rgba(15,23,42,0.12)] hover:bg-white active:scale-95 transition-all disabled:opacity-50 z-10"
      >
        <RefreshCw size={13} className={locLoading ? 'animate-spin' : ''} />
        내 위치
      </button>

      {/* 로딩 오버레이 */}
      {!mapReady && !loadError && (
        <div className="absolute inset-0 bg-white/55 backdrop-blur-sm flex items-center justify-center">
          <div className="flex flex-col items-center gap-2">
            <span className="text-[32px] animate-bounce">🐢</span>
            <p className="text-[11px] font-semibold text-gray-400">지도 불러오는 중...</p>
          </div>
        </div>
      )}
    </div>
  )
}
