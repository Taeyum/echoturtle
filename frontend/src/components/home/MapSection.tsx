import { useEffect, useRef, useState, useCallback } from 'react'
import { Crosshair, RefreshCw } from 'lucide-react'
import { loadKakaoMapSDK, isKakaoKeySet } from '@/utils/kakaoMap'
import type { TurtleRobot } from '@/types'

function turtleOverlayHtml(t: TurtleRobot, index: number) {
  const isMom = index === 0
  const color = isMom ? '#059669' : '#0284C7'
  const shell = isMom
    ? 'linear-gradient(135deg,#86EFAC,#15803D)'
    : 'linear-gradient(135deg,#7DD3FC,#0284C7)'
  return `
    <div style="display:flex;flex-direction:column;align-items:center;gap:4px;transform:translateX(-50%)">
      <div style="
        position:relative;width:38px;height:30px;border-radius:55% 55% 48% 48%;
        background:${shell};border:2px solid #fff;
        box-shadow:0 0 0 7px ${color}22,0 10px 24px ${color}44;
      ">
        <div style="
          position:absolute;left:7px;top:6px;width:24px;height:13px;
          border-top:2px solid rgba(255,255,255,.62);
          border-bottom:2px solid rgba(15,23,42,.12);
          border-radius:999px;opacity:.9;
        "></div>
        <div style="
          position:absolute;left:50%;top:2px;width:2px;height:25px;
          background:rgba(255,255,255,.38);transform:translateX(-50%) rotate(-14deg);
          border-radius:999px;
        "></div>
      </div>
      <div style="
        background:rgba(17,24,39,.84);color:#fff;
        font-size:9px;font-weight:800;
        padding:2px 7px;border-radius:99px;
        white-space:nowrap;box-shadow:0 4px 12px rgba(15,23,42,.16);
      ">${t.name}</div>
    </div>
  `
}

const MY_LOCATION_HTML = `
  <div style="position:relative;width:28px;height:28px">
    <div style="
      position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);
      width:14px;height:14px;border-radius:50%;
      background:#2563EB;border:2.5px solid #fff;
      box-shadow:0 0 0 6px #2563EB22,0 2px 8px #2563EB88;
    "></div>
  </div>
`

const CLEANUP_LOCATION_HTML = `
  <div style="position:relative;width:28px;height:34px">
    <div style="
      position:absolute;left:50%;bottom:2px;
      width:24px;height:24px;border-radius:50% 50% 50% 0;
      background:linear-gradient(135deg,#EF4444,#991B1B);
      transform:translateX(-50%) rotate(-45deg);
      transform-origin:center;
      border:2px solid #fff;
      box-shadow:0 8px 18px rgba(153,27,27,.28);
    ">
      <div style="
        position:absolute;left:50%;top:50%;
        width:7px;height:7px;border-radius:50%;
        background:#fff;transform:translate(-50%,-50%);
      "></div>
    </div>
  </div>
`

interface Props {
  turtles: TurtleRobot[]
  cleanupLocation?: {
    lat: number
    lng: number
    name?: string
  } | null
}

export default function MapSection({ turtles, cleanupLocation }: Props) {
  const containerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<any>(null)
  const overlaysRef = useRef<any[]>([])
  const myOverlayRef = useRef<any>(null)
  const cleanupOverlayRef = useRef<any>(null)
  const cleanupCenterKeyRef = useRef<string | null>(null)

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
        const defaultCenter = cleanupLocation && cleanupLocation.lat !== 0 && cleanupLocation.lng !== 0
          ? new window.kakao.maps.LatLng(cleanupLocation.lat, cleanupLocation.lng)
          : turtles[0]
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

  // 플로깅 시작 위치 마커 갱신
  useEffect(() => {
    if (!mapReady || !mapRef.current) return

    if (cleanupOverlayRef.current) {
      cleanupOverlayRef.current.setMap(null)
      cleanupOverlayRef.current = null
    }

    if (!cleanupLocation || cleanupLocation.lat === 0 || cleanupLocation.lng === 0) {
      cleanupCenterKeyRef.current = null
      return
    }

    const latlng = new window.kakao.maps.LatLng(cleanupLocation.lat, cleanupLocation.lng)
    cleanupOverlayRef.current = new window.kakao.maps.CustomOverlay({
      position: latlng,
      content: CLEANUP_LOCATION_HTML,
      xAnchor: 0.5,
      yAnchor: 1,
    })
    cleanupOverlayRef.current.setMap(mapRef.current)

    const cleanupCenterKey = `${cleanupLocation.lat}:${cleanupLocation.lng}`
    if (cleanupCenterKeyRef.current !== cleanupCenterKey) {
      cleanupCenterKeyRef.current = cleanupCenterKey
      mapRef.current.setCenter(latlng)
      mapRef.current.setLevel(4)
    }
  }, [cleanupLocation?.lat, cleanupLocation?.lng, mapReady])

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
            xAnchor: 0.5,
            yAnchor: 0.5,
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

  const handleCleanupLocation = useCallback(() => {
    if (!mapRef.current || !cleanupLocation || cleanupLocation.lat === 0 || cleanupLocation.lng === 0) return
    const latlng = new window.kakao.maps.LatLng(cleanupLocation.lat, cleanupLocation.lng)
    mapRef.current.setCenter(latlng)
    mapRef.current.setLevel(4)
  }, [cleanupLocation])

  if (loadError) {
    return (
      <div className="mx-5 relative flex h-[202px] flex-shrink-0 items-center justify-center overflow-hidden rounded-[28px] border border-white/70 bg-white/84 shadow-[0_16px_40px_rgba(15,118,110,0.09)] backdrop-blur-xl">
        <p className="px-6 text-center text-[12px] font-semibold text-gray-400">
          지도를 불러올 수 없어요. .env에 VITE_KAKAO_MAP_KEY를 확인해주세요.
        </p>
      </div>
    )
  }

  return (
    <div className="mx-5 relative h-[202px] flex-shrink-0 overflow-hidden rounded-[28px] border border-white/70 bg-white/84 shadow-[0_16px_40px_rgba(15,118,110,0.09)] backdrop-blur-xl">
      <div ref={containerRef} className="h-full w-full" />
      <div className="pointer-events-none absolute inset-0 z-[1] bg-[radial-gradient(circle_at_20%_18%,rgba(34,197,94,0.16),transparent_34%),linear-gradient(180deg,rgba(255,255,255,0.48)_0%,rgba(240,253,250,0.12)_34%,rgba(14,165,233,0.10)_100%)]" />
      <div className="pointer-events-none absolute inset-x-0 bottom-0 z-[1] h-16 bg-[repeating-radial-gradient(ellipse_at_bottom,rgba(255,255,255,0.34)_0_1px,transparent_1px_12px)] opacity-45" />

      {/* 내 위치 버튼 */}
      <button
        onClick={handleMyLocation}
        disabled={locLoading || !mapReady}
        className="absolute bottom-3 left-3 z-10 flex items-center gap-1.5 rounded-full border border-gray-100 bg-white px-3 py-1.5 text-[11px] font-bold text-gray-700 shadow-[0_8px_18px_rgba(15,23,42,0.12)] transition-all active:scale-95 disabled:opacity-50"
      >
        <RefreshCw size={13} className={locLoading ? 'animate-spin' : ''} />
        내 위치
      </button>

      <button
        onClick={handleCleanupLocation}
        disabled={!mapReady || !cleanupLocation || cleanupLocation.lat === 0 || cleanupLocation.lng === 0}
        className="absolute bottom-3 right-3 z-10 flex items-center gap-1.5 rounded-full border border-red-100 bg-white px-3 py-1.5 text-[11px] font-bold text-red-600 shadow-[0_8px_18px_rgba(153,27,27,0.12)] transition-all active:scale-95 disabled:opacity-45"
      >
        <Crosshair size={13} />
        플로깅 위치
      </button>

      {/* 로딩 오버레이 */}
      {!mapReady && !loadError && (
        <div className="absolute inset-0 flex items-center justify-center bg-white/75 backdrop-blur-sm">
          <div className="flex flex-col items-center gap-3">
            <span className="h-8 w-8 animate-pulse rounded-full border-4 border-gray-100 border-t-emerald-500" />
            <p className="text-[11px] font-semibold text-gray-400">지도 불러오는 중...</p>
          </div>
        </div>
      )}
    </div>
  )
}
