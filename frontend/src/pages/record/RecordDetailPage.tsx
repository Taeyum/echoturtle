import { useEffect, useMemo, useRef, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { ChevronLeft, ImageOff, MapPin, X } from 'lucide-react'
import Matter from 'matter-js'
import { recordApi } from '@/api/record'
import { ROUTES } from '@/constants/routes'
import { isKakaoKeySet, loadKakaoBasicMap } from '@/utils/kakaoMap'
import type { OfficialRecordDetail, RecordTrashPhotoCursorResponse } from '@/types'
import backgroundPng from '@/assets/background.png'
import trashBinPng from '@/assets/record/trashbin.png'
import trashBinFrontPng from '@/assets/record/trashbin_front.png'
import { ApiError } from '@/types/error'

type TrashItem = OfficialRecordDetail['collectionByType'][number]

const T = {
  mapLoadFailed: '\uc9c0\ub3c4\ub97c \ubd88\ub7ec\uc624\uc9c0 \ubabb\ud588\uc5b4\uc694',
  noLocationTitle: '\ub4f1\ub85d\ub41c \uc704\uce58 \uc815\ubcf4\uac00 \uc5c6\uc5b4\uc694',
  noLocationDescription: '\uc774 \ud50c\ub85c\uae45\uc740 \uc7a5\uc18c \uc5c6\uc774 \uae30\ub85d\ub418\uc5c8\uc2b5\ub2c8\ub2e4.',
  countUnit: '\uac74',
  photo: '\uc0ac\uc9c4',
  photoUnit: '\uc7a5',
  noPhoto: '\uc0ac\uc9c4 \uc5c6\uc74c',
  close: '\ub2eb\uae30',
  collectedPhoto: '\uc218\uac70 \uc0ac\uc9c4',
  noPhotoByType: '\uc774 \uc885\ub958\uc758 \uc0ac\uc9c4\uc740 \uc544\uc9c1 \uc5c6\uc5b4\uc694',
  photoLoadFailed: '\uc0ac\uc9c4\uc744 \ubcfc \uad8c\ud55c\uc774 \uc5c6\uac70\ub098 \ubd88\ub7ec\uc624\uc9c0 \ubabb\ud588\uc5b4\uc694',
  loadingMore: '\ubd88\ub7ec\uc624\ub294 \uc911',
  loadMorePhotos: '\uc0ac\uc9c4 \ub354 \ubcf4\uae30',
  notCountedYet: '\uc9d1\uacc4 \uc804',
  officialRecord: '\ud130\ud2c0 \ud50c\ub85c\uae45 \uae30\ub85d',
  collectedCount: '\uc218\uac70\uac74\uc218',
  participants: '\ucc38\uc5ec\uc790',
  uncollected: '\ubbf8\uc218\uac70',
  distribution: '\uc885\ub958\ubcc4 \uc4f0\ub808\uae30',
  distributionTitle: '\uc5b4\ub5a4 \uc4f0\ub808\uae30\uac00 \uac00\uc7a5 \ub9ce\uc558\uc744\uae4c\uc694?',
  gravityPreviewDescription:
    '\uc218\uac70\ub41c \uc4f0\ub808\uae30 \uc218\ub97c \uc885\ub958\ubcc4\ub85c \ud655\uc778\ud574\ubcf4\uc138\uc694.',
  gravityPreviewButton: '\ud655\uc778 \ud574\ubcf4\uae30',
  photoHint: '\uc6d0\uc744 \ub204\ub974\uc2dc\uba74 \uc0ac\uc9c4\uc744 \ubcf4\uc2e4 \uc218 \uc788\uc5b4\uc694',
  disposalPrompt: '\uc4f0\ub808\uae30\ud1b5\uc5d0 \ubc84\ub824\uc8fc\uc138\uc694',
  disposalButton: '\uc544\ub798\ub85c \ubc84\ub9ac\uae30',
  impactThanks: '\uad00\uc2ec\uc744 \uac00\uc838\uc8fc\uc154\uc11c \uac10\uc0ac\ud574\uc694.',
  impactPrefix: '\uc624\ub298 \uc218\uac70\ud55c',
  impactSuffix: '\uac1c\uc758 \uc4f0\ub808\uae30 \ub355\ubd84\uc5d0',
  impactMessage: '\uac70\ubd81\uc774\ub4e4\uc774 \ub3cc\uc544\uac08 \ubc14\ub2e4\uac00 \uc870\uae08 \ub354 \uae68\ub057\ud574\uc84c\uc5b4\uc694.',
  emptyDistribution: '\uc544\uc9c1 \ubd84\ub958\ub41c \uc218\uac70 \uae30\ub85d\uc774 \uc5c6\uc5b4\uc694',
  descriptionTitle: '\ud50c\ub85c\uae45 \uc18c\uac1c',
  notFoundTitle: '\uae30\ub85d\uc744 \ucc3e\uc744 \uc218 \uc5c6\uc5b4\uc694',
  notFoundDescription: '\uc0ad\uc81c\ub418\uc5c8\uac70\ub098 \uc811\uadfc\ud560 \uc218 \uc5c6\ub294 \ud50c\ub85c\uae45 \uae30\ub85d\uc785\ub2c8\ub2e4.',
  errorTitle: '\uae30\ub85d\uc744 \ubd88\ub7ec\uc624\uc9c0 \ubabb\ud588\uc5b4\uc694',
  errorDescription: '\uc7a0\uc2dc \ud6c4 \ub2e4\uc2dc \uc2dc\ub3c4\ud574\uc8fc\uc138\uc694.',
  retry: '\ub2e4\uc2dc \uc2dc\ub3c4',
  goBack: '\ub4a4\ub85c\uac00\uae30',
} as const

const fadeUp = {
  hidden: { opacity: 0, y: 18 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.07, duration: 0.42, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

const TRASH_TONES: Record<string, { bg: string; text: string; ring: string; shadow: string }> = {
  CIGARETTE: {
    bg: 'from-red-400 to-orange-400',
    text: 'text-red-950',
    ring: 'ring-red-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(248,113,113,0.22)]',
  },
  PLASTIC_BOTTLE: {
    bg: 'from-sky-300 to-cyan-400',
    text: 'text-sky-950',
    ring: 'ring-sky-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(56,189,248,0.2)]',
  },
  PLASTIC_BAG: {
    bg: 'from-teal-200 to-emerald-300',
    text: 'text-emerald-950',
    ring: 'ring-emerald-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(52,211,153,0.18)]',
  },
  CAN: {
    bg: 'from-emerald-300 to-lime-300',
    text: 'text-emerald-950',
    ring: 'ring-emerald-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(16,185,129,0.2)]',
  },
  PAPER: {
    bg: 'from-yellow-200 to-amber-300',
    text: 'text-amber-950',
    ring: 'ring-amber-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(251,191,36,0.2)]',
  },
  BOTTLE_CAP: {
    bg: 'from-indigo-300 to-violet-300',
    text: 'text-indigo-950',
    ring: 'ring-indigo-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(129,140,248,0.2)]',
  },
  PLASTIC_CONTAINER: {
    bg: 'from-blue-300 to-sky-300',
    text: 'text-blue-950',
    ring: 'ring-blue-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(96,165,250,0.19)]',
  },
  STYROFOAM: {
    bg: 'from-slate-200 to-slate-300',
    text: 'text-slate-800',
    ring: 'ring-slate-200/80',
    shadow: 'shadow-[0_18px_38px_rgba(148,163,184,0.18)]',
  },
  GLASS_BOTTLE: {
    bg: 'from-green-300 to-teal-300',
    text: 'text-green-950',
    ring: 'ring-green-200/70',
    shadow: 'shadow-[0_18px_38px_rgba(45,212,191,0.18)]',
  },
}

function MetricCard({ value, label, tone }: { value: string | number; label: string; tone: string }) {
  return (
    <div className="rounded-[20px] border border-white/55 bg-white/64 px-2 py-4 text-center shadow-[0_12px_30px_rgba(15,23,42,0.06)] backdrop-blur-xl">
      <p className={`text-[24px] font-black leading-none tracking-[-0.04em] ${tone}`}>
        {typeof value === 'number' ? value.toLocaleString() : value}
      </p>
      <p className="mt-1.5 text-[10px] font-black text-slate-400">{label}</p>
    </div>
  )
}

function RecordLocationMap({ record }: { record: OfficialRecordDetail }) {
  const containerRef = useRef<HTMLDivElement | null>(null)
  const mapRef = useRef<any>(null)
  const markerRef = useRef<any>(null)
  const [failed, setFailed] = useState(false)
  const location = record.location

  useEffect(() => {
    if (!location) return

    if (!isKakaoKeySet()) {
      setFailed(true)
      return
    }

    let disposed = false

    loadKakaoBasicMap()
      .then(() => {
        if (disposed || !containerRef.current) return
        const center = new window.kakao.maps.LatLng(location.lat, location.lng)

        if (!mapRef.current) {
          mapRef.current = new window.kakao.maps.Map(containerRef.current, {
            center,
            level: 4,
            draggable: true,
            scrollwheel: false,
          })
        } else {
          mapRef.current.setCenter(center)
        }

        if (markerRef.current) markerRef.current.setMap(null)
        markerRef.current = new window.kakao.maps.Marker({
          position: center,
          map: mapRef.current,
        })
      })
      .catch(() => setFailed(true))

    return () => {
      disposed = true
    }
  }, [location])

  if (!location) {
    return (
      <div className="relative flex h-[230px] flex-col items-center justify-center overflow-hidden rounded-[26px] border border-white/55 bg-white/55 text-center shadow-[0_20px_46px_rgba(15,118,110,0.12)]">
        <MapPin size={26} className="text-emerald-600" />
        <p className="mt-2 text-[13px] font-black text-slate-700">{T.noLocationTitle}</p>
        <p className="mt-1 text-[11px] font-bold text-slate-400">{T.noLocationDescription}</p>
      </div>
    )
  }

  return (
    <div className="relative overflow-hidden rounded-[26px] border border-white/55 bg-white/55 shadow-[0_20px_46px_rgba(15,118,110,0.12)]">
      <div ref={containerRef} className="h-[230px] w-full bg-slate-100" />
      {failed && (
        <div className="absolute inset-0 flex flex-col items-center justify-center bg-slate-100 text-center">
          <MapPin size={26} className="text-emerald-600" />
          <p className="mt-2 text-[12px] font-bold text-slate-500">{T.mapLoadFailed}</p>
        </div>
      )}
      <div className="absolute bottom-3 left-3 right-3 rounded-[20px] border border-white/55 bg-white/82 px-4 py-3 shadow-[0_12px_28px_rgba(15,23,42,0.08)] backdrop-blur-xl">
        <p className="flex min-w-0 items-center gap-2 text-[13px] font-black text-slate-800">
          <MapPin size={16} className="shrink-0 text-emerald-600" />
          <span className="truncate">{location.name}</span>
        </p>
      </div>
    </div>
  )
}

function TrashGravityDiagram({
  items,
  disposalReady,
  collectedCount,
  onSelect,
}: {
  items: TrashItem[]
  disposalReady: boolean
  collectedCount: number
  onSelect: (item: TrashItem) => void
}) {
  const containerRef = useRef<HTMLDivElement | null>(null)
  const binAnchorRef = useRef<HTMLDivElement | null>(null)
  const itemRefs = useRef<Record<string, HTMLButtonElement | null>>({})
  const bodiesRef = useRef<Array<{ item: TrashItem; body: Matter.Body; radius: number }>>([])
  const engineRef = useRef<Matter.Engine | null>(null)
  const floorBodyRef = useRef<Matter.Body | null>(null)
  const binBodiesRef = useRef<Matter.Body[]>([])
  const disposalStartedRef = useRef(false)
  const [started, setStarted] = useState(false)
  const [disposalStarted, setDisposalStarted] = useState(false)
  const [photoHintVisible, setPhotoHintVisible] = useState(false)
  const [photoHintDismissed, setPhotoHintDismissed] = useState(false)
  const itemsKey = useMemo(() => items.map((item) => `${item.type}:${item.count}:${item.photoCount}`).join('|'), [items])
  const sortedItems = useMemo(() => [...items].sort((a, b) => b.count - a.count).slice(0, 10), [itemsKey])
  const maxCount = Math.max(...sortedItems.map((item) => item.count), 1)
  const hasPhotoItem = sortedItems.some((item) => item.photoCount > 0 && !!item.photosEndpoint)

  const getRadius = (item: TrashItem, width: number) => {
    const ratio = item.count / maxCount
    const emphasizedRatio = Math.pow(ratio, 1.35)
    const maxRadius = Math.min(110, Math.max(86, width * 0.29))
    const minRadius = Math.min(54, Math.max(48, width * 0.14))
    return Math.round(minRadius + emphasizedRatio * (maxRadius - minRadius))
  }

  useEffect(() => {
    const container = containerRef.current
    if (!started || !container || sortedItems.length === 0) return

    let frameId = 0
    let dropTimeouts: number[] = []
    const engine = Matter.Engine.create({
      gravity: { x: 0, y: 1.65, scale: 0.001 },
    })
    engineRef.current = engine
    engine.positionIterations = 10
    engine.velocityIterations = 8

    const setupWorld = () => {
      dropTimeouts.forEach((id) => window.clearTimeout(id))
      dropTimeouts = []

      const width = container.clientWidth
      const height = container.clientHeight
      const wall = 140
      const padding = 8

      Matter.Composite.clear(engine.world, false, true)
      bodiesRef.current = []
      binBodiesRef.current = []

      const floor = Matter.Bodies.rectangle(width / 2, height + wall / 2 - padding, width + wall * 2, wall, {
          isStatic: true,
          friction: 0.95,
        })
      floorBodyRef.current = floor

      Matter.World.add(engine.world, [
        floor,
        Matter.Bodies.rectangle(-wall / 2 + padding, height / 2, wall, height * 2.4, { isStatic: true }),
        Matter.Bodies.rectangle(width + wall / 2 - padding, height / 2, wall, height * 2.4, { isStatic: true }),
      ])

      sortedItems.forEach((item, index) => {
        const radius = getRadius(item, width)
        const lanes = Math.min(6, Math.max(3, sortedItems.length))
        const laneOrder = [2, 4, 1, 5, 0, 3]
        const lane = laneOrder[index % lanes] ?? index % lanes
        const laneWidth = width / lanes
        const jitter = ((index * 37) % 29) - 14
        const x = Math.min(width - radius - 12, Math.max(radius + 12, laneWidth * (lane + 0.5) + jitter))
        const y = -radius * 2 - index * 26
        const body = Matter.Bodies.circle(x, y, radius, {
          restitution: 0.18,
          friction: 0.04,
          frictionStatic: 0,
          frictionAir: 0.006,
          density: 0.0032,
          slop: 0.08,
        })
        Matter.Body.setVelocity(body, {
          x: ((index % 3) - 1) * 1.1,
          y: 0,
        })
        Matter.Body.setAngularVelocity(body, (index % 2 === 0 ? 1 : -1) * 0.035)
        const node = itemRefs.current[item.type]
        if (node) {
          node.style.width = `${radius * 2}px`
          node.style.height = `${radius * 2}px`
          node.style.setProperty('--bubble-label-size', `${Math.max(13, Math.min(19, radius * 0.22))}px`)
          node.style.setProperty('--bubble-count-size', `${Math.max(20, Math.min(34, radius * 0.36))}px`)
          node.style.setProperty('--bubble-meta-size', `${Math.max(10, Math.min(16, radius * 0.16))}px`)
          node.style.opacity = '0'
          node.style.transform = `translate3d(${x - radius}px, ${y - radius}px, 0)`
        }
        bodiesRef.current.push({ item, body, radius })
        dropTimeouts.push(window.setTimeout(() => Matter.World.add(engine.world, body), index * 180))
      })
    }

    const tick = () => {
      Matter.Engine.update(engine, 1000 / 60)
      bodiesRef.current.forEach(({ item, body, radius }) => {
        const node = itemRefs.current[item.type]
        if (!node || !Matter.Composite.get(engine.world, body.id, 'body')) return
        Matter.Body.applyForce(body, body.position, { x: 0, y: body.mass * 0.00022 })
        if (disposalStartedRef.current && containerRef.current) {
          const centerX = containerRef.current.clientWidth / 2
          const intakeY = containerRef.current.clientHeight * 0.76
          const pullX = Math.max(-0.00032, Math.min(0.00032, (centerX - body.position.x) * 0.000004))
          const pullY = Math.max(0.0001, Math.min(0.00044, (intakeY - body.position.y) * 0.0000014))
          Matter.Body.applyForce(body, body.position, { x: body.mass * pullX, y: body.mass * pullY })
          node.style.zIndex = '7'
        }
        node.style.opacity = '1'
        node.style.transform = `translate3d(${body.position.x - radius}px, ${body.position.y - radius}px, 0) rotate(${body.angle}rad)`
      })
      frameId = window.requestAnimationFrame(tick)
    }

    setupWorld()
    frameId = window.requestAnimationFrame(tick)

    return () => {
      dropTimeouts.forEach((id) => window.clearTimeout(id))
      window.cancelAnimationFrame(frameId)
      Matter.Composite.clear(engine.world, false, true)
      Matter.Engine.clear(engine)
      engineRef.current = null
      floorBodyRef.current = null
      binBodiesRef.current = []
    }
  }, [maxCount, sortedItems, started])

  useEffect(() => {
    setPhotoHintVisible(false)
    if (!started || !hasPhotoItem || photoHintDismissed || sortedItems.length === 0) return

    const timeoutId = window.setTimeout(() => {
      setPhotoHintVisible(true)
    }, sortedItems.length * 180 + 1300)

    return () => window.clearTimeout(timeoutId)
  }, [hasPhotoItem, itemsKey, photoHintDismissed, sortedItems.length, started])

  useEffect(() => {
    disposalStartedRef.current = disposalStarted
    if (!disposalStarted || !engineRef.current || !containerRef.current || !floorBodyRef.current) return

    const timeoutId = window.setTimeout(() => {
      const engine = engineRef.current
      const container = containerRef.current
      const floor = floorBodyRef.current
      if (!engine || !container || !floor) return

      const width = container.clientWidth
      const height = container.clientHeight
      const binBottomY = height - 86
      const binWallHeight = 260
      const binTopWidth = width * 0.74
      const binBottomWidth = width * 0.36
      const binTopY = binBottomY - binWallHeight
      const binTopLeft = width / 2 - binTopWidth / 2
      const binTopRight = width / 2 + binTopWidth / 2
      const binBottomLeft = width / 2 - binBottomWidth / 2
      const binBottomRight = width / 2 + binBottomWidth / 2

      Matter.Body.setPosition(floor, { x: width / 2, y: binBottomY })

      const wallThickness = 34
      const binLeftWall = Matter.Bodies.fromVertices(
        0,
        0,
        [[
          { x: binTopLeft - wallThickness, y: binTopY },
          { x: binTopLeft, y: binTopY },
          { x: binBottomLeft, y: binBottomY },
          { x: binBottomLeft - wallThickness, y: binBottomY },
        ]],
        {
          isStatic: true,
          friction: 0.2,
        },
        true,
      )
      const binRightWall = Matter.Bodies.fromVertices(
        0,
        0,
        [[
          { x: binTopRight, y: binTopY },
          { x: binTopRight + wallThickness, y: binTopY },
          { x: binBottomRight + wallThickness, y: binBottomY },
          { x: binBottomRight, y: binBottomY },
        ]],
        {
          isStatic: true,
          friction: 0.2,
        },
        true,
      )
      if (!binLeftWall || !binRightWall) return
      Matter.Body.setStatic(binLeftWall, true)
      Matter.Body.setStatic(binRightWall, true)
      binLeftWall.friction = 0.2
      binRightWall.friction = 0.2
      if (binBodiesRef.current.length > 0) {
        Matter.World.remove(engine.world, binBodiesRef.current)
      }
      binBodiesRef.current = [binLeftWall, binRightWall]
      Matter.World.add(engine.world, binBodiesRef.current)

      bodiesRef.current.forEach(({ body }, index) => {
        Matter.Body.setVelocity(body, {
          x: (index % 2 === 0 ? 1 : -1) * 0.5,
          y: 12.5,
        })
        Matter.Body.applyForce(body, body.position, { x: 0, y: body.mass * 0.026 })
      })
    }, 760)

    return () => window.clearTimeout(timeoutId)
  }, [disposalStarted])

  const startDisposal = () => {
    if (disposalStartedRef.current) return
    disposalStartedRef.current = true
    setDisposalStarted(true)
    window.setTimeout(() => {
      binAnchorRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' })
    }, 120)
  }

  return (
    <div
      ref={containerRef}
      onWheel={(event) => {
        if (disposalReady && !disposalStarted && event.deltaY > 24) startDisposal()
      }}
      className={`relative overflow-hidden transition-[height] duration-700 ease-out ${
        disposalStarted ? 'h-[820px]' : 'h-[500px]'
      }`}
    >
      <div className="pointer-events-none absolute inset-x-0 top-0 h-[500px] rounded-[28px] border border-white/10 bg-[radial-gradient(circle_at_50%_0%,rgba(255,255,255,0.13),transparent_54%)]" />
      <div className="pointer-events-none absolute inset-x-8 top-[446px] h-14 rounded-full bg-emerald-100/10 blur-xl" />
      <div className="pointer-events-none absolute inset-x-10 top-[490px] h-px bg-white/10" />
      {!started && (
        <div className="absolute inset-x-0 top-0 z-10 flex h-[500px] flex-col items-center justify-center bg-slate-950/20 px-6 text-center backdrop-blur-[1px]">
          <p className="text-[13px] font-bold leading-relaxed text-slate-200">{T.gravityPreviewDescription}</p>
          <button
            type="button"
            onClick={() => setStarted(true)}
            className="mt-4 rounded-full bg-white px-6 py-3 text-[14px] font-black text-slate-950 shadow-[0_16px_34px_rgba(0,0,0,0.2)] active:scale-95"
          >
            {T.gravityPreviewButton}
          </button>
        </div>
      )}
      <AnimatePresence>
        {disposalStarted && (
          <motion.div
            key="impact-message"
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 14 }}
            transition={{ delay: 1.1, duration: 0.45 }}
            className="absolute inset-x-5 top-6 z-20 rounded-[24px] border border-white/12 bg-slate-950/36 px-5 py-4 text-center shadow-[0_16px_36px_rgba(0,0,0,0.18)] backdrop-blur-md"
          >
            <p className="text-[20px] font-black text-white">{T.impactThanks}</p>
            <p className="mt-3 text-[16px] font-bold leading-relaxed text-slate-100">
              오늘 수거한 <span className="text-emerald-200">{collectedCount.toLocaleString()}</span>개의 쓰레기 덕분에
              <br />
              거북이들이 돌아갈 바다가
              <br />
              더 깨끗해졌어요 ♡
            </p>
          </motion.div>
        )}
        {disposalReady && started && !disposalStarted && (
          <motion.div
            key="disposal-prompt"
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 12 }}
            className="absolute inset-x-5 bottom-5 z-20 flex flex-col items-center"
          >
            <p className="rounded-full bg-white/90 px-4 py-2 text-[13px] font-black text-slate-900 shadow-[0_14px_30px_rgba(0,0,0,0.14)]">
              {T.disposalPrompt}
            </p>
            <button
              type="button"
              onClick={startDisposal}
              aria-label={T.disposalButton}
              className="relative mt-3 flex h-12 w-12 items-center justify-center rounded-full bg-emerald-400 text-transparent shadow-[0_16px_34px_rgba(16,185,129,0.28)] after:absolute after:h-3 after:w-3 after:rotate-45 after:border-b-[3px] after:border-r-[3px] after:border-emerald-950 active:scale-95"
            >
              ↓
            </button>
          </motion.div>
        )}
        {photoHintVisible && started && !disposalStarted && (
          <motion.div
            key="photo-hint"
            initial={{ opacity: 0, y: -8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            className="pointer-events-none absolute inset-x-5 top-5 z-20 flex justify-center"
          >
            <p className="animate-pulse rounded-full border border-white/55 bg-slate-950/82 px-4 py-2.5 text-center text-[13px] font-black text-white shadow-[0_18px_38px_rgba(0,0,0,0.32)] backdrop-blur-md">
              {T.photoHint}
            </p>
          </motion.div>
        )}
      </AnimatePresence>
      {started && sortedItems.map((item) => {
        const tone = TRASH_TONES[item.type] ?? TRASH_TONES.STYROFOAM
        const hasPhotos = item.photoCount > 0 && !!item.photosEndpoint
        return (
          <button
            key={item.type}
            ref={(node) => {
              itemRefs.current[item.type] = node
            }}
            type="button"
            onClick={() => {
              if (hasPhotos) {
                setPhotoHintDismissed(true)
                setPhotoHintVisible(false)
                onSelect(item)
              }
            }}
            disabled={!hasPhotos}
            aria-disabled={!hasPhotos}
            className={`absolute left-0 top-0 flex touch-manipulation select-none flex-col items-center justify-center rounded-full bg-gradient-to-br ${tone.bg} ${tone.text} ${tone.shadow} ring-4 ${tone.ring} transition-[filter,opacity] duration-200 ${
              hasPhotos ? 'cursor-pointer active:brightness-110' : 'cursor-default grayscale-[0.35]'
            }`}
            style={{ opacity: 0, willChange: 'transform' }}
          >
            <span className="max-w-[76%] break-keep text-center font-black leading-tight [font-size:var(--bubble-label-size)]">{item.label}</span>
            <span className="mt-1 font-black leading-none tracking-[-0.04em] [font-size:var(--bubble-count-size)]">
              {item.count.toLocaleString()}
              {T.countUnit}
            </span>
            <span className="mt-1 font-extrabold opacity-70 [font-size:var(--bubble-meta-size)]">
              {hasPhotos ? `${T.photo} ${item.photoCount}${T.photoUnit}` : T.noPhoto}
            </span>
          </button>
        )
      })}
      <div
        className={`pointer-events-none absolute left-1/2 bottom-[-18px] z-[2] flex w-[126%] -translate-x-1/2 justify-center transition-all duration-700 ${
          disposalStarted ? 'translate-y-0 opacity-100' : 'translate-y-28 opacity-0'
        }`}
      >
        <img src={trashBinPng} alt="" className="w-full max-w-none" />
      </div>
      <div
        className={`pointer-events-none absolute left-1/2 bottom-[-18px] z-[30] flex w-[126%] -translate-x-1/2 justify-center transition-all duration-700 ${
          disposalStarted ? 'translate-y-0 opacity-100' : 'translate-y-28 opacity-0'
        }`}
      >
        <img src={trashBinFrontPng} alt="" className="w-full max-w-none" />
      </div>
      {disposalStarted && (
        <>
          <div className="pointer-events-none absolute bottom-0 left-0 top-[470px] z-20 w-[6.5%] bg-[#252b3a]" />
          <div className="pointer-events-none absolute bottom-0 right-0 top-[470px] z-20 w-[6.5%] bg-[#252b3a]" />
        </>
      )}
      <div ref={binAnchorRef} className="absolute bottom-0 h-px w-px" />
    </div>
  )
}

function PhotoSheet({
  record,
  selected,
  onClose,
}: {
  record: OfficialRecordDetail
  selected: TrashItem | null
  onClose: () => void
}) {
  const objectUrlsRef = useRef<Set<string>>(new Set())
  const [photoSrcMap, setPhotoSrcMap] = useState<Record<string, string>>({})
  const canFetch = !!selected?.photosEndpoint

  const photosQuery = useInfiniteQuery<RecordTrashPhotoCursorResponse>({
    queryKey: ['record', 'official', record.raidId, 'trash-photos', selected?.type],
    queryFn: ({ pageParam }) =>
      recordApi
        .getOfficialTrashPhotos(record.raidId, {
          trashType: selected!.type,
          cursor: typeof pageParam === 'string' ? pageParam : undefined,
          size: 20,
        })
        .then((r) => r.data),
    initialPageParam: null,
    getNextPageParam: (lastPage) => (lastPage.hasNext ? lastPage.nextCursor : undefined),
    enabled: canFetch,
  })

  const photos = useMemo(() => photosQuery.data?.pages.flatMap((page) => page.photos) ?? [], [photosQuery.data])

  useEffect(() => {
    objectUrlsRef.current.forEach((url) => URL.revokeObjectURL(url))
    objectUrlsRef.current.clear()
    setPhotoSrcMap({})

    if (!photos.length) return
    let disposed = false

    void Promise.all(
      photos.map(async (photo) => {
        if (photo.imageUrl && /^https?:\/\//i.test(photo.imageUrl)) {
          return [photo.photoId, photo.imageUrl] as const
        }
        try {
          const res = await recordApi.getRaidPhotoBlob(record.raidId, photo.photoId)
          const objectUrl = URL.createObjectURL(res.data)
          objectUrlsRef.current.add(objectUrl)
          return [photo.photoId, objectUrl] as const
        } catch {
          return [photo.photoId, null] as const
        }
      }),
    ).then((entries) => {
      if (disposed) return
      setPhotoSrcMap(Object.fromEntries(entries.filter((entry): entry is readonly [string, string] => !!entry[1])))
    })

    return () => {
      disposed = true
    }
  }, [photos, record.raidId])

  useEffect(() => {
    return () => {
      objectUrlsRef.current.forEach((url) => URL.revokeObjectURL(url))
      objectUrlsRef.current.clear()
    }
  }, [])

  return (
    <AnimatePresence>
      {selected && (
        <motion.div className="fixed inset-0 z-50" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
          <button type="button" aria-label={T.close} onClick={onClose} className="absolute inset-0 bg-slate-950/35 backdrop-blur-[2px]" />
          <motion.div
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 320, damping: 32 }}
            className="absolute bottom-0 left-0 right-0 max-h-[78vh] overflow-hidden rounded-t-[34px] border border-white/60 bg-[#f4fbf8] shadow-[0_-20px_60px_rgba(15,23,42,0.2)]"
          >
            <div className="flex items-start justify-between gap-4 border-b border-white/70 px-5 pb-4 pt-5">
              <div>
                <p className="text-[12px] font-black text-red-500">{T.collectedPhoto}</p>
                <h2 className="mt-1 text-[22px] font-black tracking-[-0.05em] text-slate-950">
                  {selected.label} {selected.count.toLocaleString()}
                  {T.countUnit}
                </h2>
              </div>
              <button
                type="button"
                onClick={onClose}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-white/80 text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.08)]"
              >
                <X size={20} />
              </button>
            </div>

            <div className="max-h-[58vh] overflow-y-auto px-5 py-5">
              {!canFetch ? (
                <div className="rounded-[24px] bg-white/70 px-4 py-10 text-center">
                  <ImageOff size={30} className="mx-auto text-slate-300" />
                  <p className="mt-3 text-[13px] font-bold text-slate-500">{T.noPhotoByType}</p>
                </div>
              ) : photosQuery.isError ? (
                <div className="rounded-[24px] bg-white/70 px-4 py-10 text-center">
                  <p className="text-[13px] font-bold text-slate-500">{T.photoLoadFailed}</p>
                </div>
              ) : photosQuery.isLoading ? (
                <div className="grid grid-cols-2 gap-3">
                  {[0, 1, 2, 3].map((i) => (
                    <div key={i} className="aspect-square animate-pulse rounded-[24px] bg-white/70" />
                  ))}
                </div>
              ) : photos.length === 0 ? (
                <div className="rounded-[24px] bg-white/70 px-4 py-10 text-center">
                  <ImageOff size={30} className="mx-auto text-slate-300" />
                  <p className="mt-3 text-[13px] font-bold text-slate-500">{T.noPhotoByType}</p>
                </div>
              ) : (
                <>
                  <div className="grid grid-cols-2 gap-3">
                    {photos.map((photo) => (
                      <div key={photo.photoId} className="aspect-square overflow-hidden rounded-[24px] bg-white/70 shadow-[0_12px_26px_rgba(15,23,42,0.07)]">
                        {photoSrcMap[photo.photoId] ? (
                          <img src={photoSrcMap[photo.photoId]} alt={`${selected.label} ${T.collectedPhoto}`} className="h-full w-full object-cover" />
                        ) : (
                          <div className="flex h-full w-full items-center justify-center text-slate-300">
                            <ImageOff size={28} />
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                  {photosQuery.hasNextPage && (
                    <button
                      type="button"
                      onClick={() => photosQuery.fetchNextPage()}
                      disabled={photosQuery.isFetchingNextPage}
                      className="mt-4 w-full rounded-[18px] bg-slate-900 py-3 text-[13px] font-black text-white disabled:opacity-50"
                    >
                      {photosQuery.isFetchingNextPage ? T.loadingMore : T.loadMorePhotos}
                    </button>
                  )}
                </>
              )}
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}

export default function RecordDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const [selectedTrash, setSelectedTrash] = useState<TrashItem | null>(null)
  const [hasViewedPhoto, setHasViewedPhoto] = useState(false)
  const backTo = (location.state as { from?: string } | null)?.from ?? ROUTES.RECORD_LIST

  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'auto' })
    document.querySelector('main')?.scrollTo({ top: 0, behavior: 'auto' })
    scrollRef.current?.scrollTo({ top: 0, behavior: 'auto' })
  }, [id])

  const {
    data: record,
    error,
    isError,
    isLoading,
    refetch,
  } = useQuery<OfficialRecordDetail>({
    queryKey: ['record', 'official', id, 'detail'],
    queryFn: () => recordApi.getOfficialRecordDetail(id!).then((r) => r.data),
    enabled: !!id,
  })

  if (isLoading || !record) {
    return (
      <div className="flex min-h-full flex-col animate-pulse bg-slate-50">
        <div className="h-16 bg-white/70" />
        <div className="mx-4 mt-4 h-[310px] rounded-[28px] bg-slate-200" />
        <div className="space-y-3 px-4 py-4">
          <div className="h-20 rounded-2xl bg-white" />
          <div className="h-52 rounded-2xl bg-white" />
        </div>
      </div>
    )
  }

  if (isError || !record) {
    const status = error instanceof ApiError ? error.status : undefined
    const isNotFound = status === 404

    return (
      <div
        className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
        style={{
          backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.98) 0%, rgba(239,249,255,0.96) 42%, rgba(248,250,252,1) 100%), url(${backgroundPng})`,
          backgroundSize: 'cover',
          backgroundPosition: 'center top',
        }}
      >
        <div className="pointer-events-none absolute inset-0">
          <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/55 blur-3xl" />
          <div className="absolute right-[-60px] top-44 h-48 w-48 rounded-full bg-sky-200/35 blur-3xl" />
        </div>

        <header className="relative z-10 flex h-16 items-center px-4">
          <button
            onClick={() => navigate(backTo)}
            className="mr-3 flex h-10 w-10 items-center justify-center rounded-full bg-white/62 text-slate-700 shadow-[0_10px_26px_rgba(15,23,42,0.07)] backdrop-blur-xl"
            type="button"
          >
            <ChevronLeft size={22} />
          </button>
        </header>

        <div className="relative z-10 flex flex-1 items-center justify-center px-5 pb-20">
          <div className="w-full rounded-[30px] border border-white/60 bg-white/66 px-5 py-10 text-center shadow-[0_22px_54px_rgba(15,118,110,0.13)] backdrop-blur-xl">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-emerald-50 text-emerald-700">
              <ImageOff size={28} />
            </div>
            <h1 className="mt-5 text-[22px] font-black tracking-[-0.05em] text-slate-950">
              {isNotFound ? T.notFoundTitle : T.errorTitle}
            </h1>
            <p className="mx-auto mt-2 max-w-[260px] text-[13px] font-bold leading-relaxed text-slate-500">
              {isNotFound ? T.notFoundDescription : T.errorDescription}
            </p>
            <div className="mt-7 flex gap-2">
              <button
                type="button"
                onClick={() => navigate(backTo)}
                className="h-12 flex-1 rounded-[18px] bg-white/80 text-[13px] font-black text-slate-600 shadow-[0_10px_24px_rgba(15,23,42,0.06)]"
              >
                {T.goBack}
              </button>
              {!isNotFound && (
                <button
                  type="button"
                  onClick={() => refetch()}
                  className="h-12 flex-1 rounded-[18px] bg-slate-900 text-[13px] font-black text-white shadow-[0_10px_24px_rgba(15,23,42,0.12)]"
                >
                  {T.retry}
                </button>
              )}
            </div>
          </div>
        </div>
      </div>
    )
  }

  const formatDate = (d: string) =>
    new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })

  const sortedTrash = [...record.collectionByType].sort((a, b) => b.count - a.count)
  const uncollected =
    record.summary.uncollected.status === 'AVAILABLE' && typeof record.summary.uncollected.count === 'number'
      ? record.summary.uncollected.count
      : '-'

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.98) 0%, rgba(239,249,255,0.96) 42%, rgba(248,250,252,1) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/55 blur-3xl" />
        <div className="absolute right-[-60px] top-44 h-48 w-48 rounded-full bg-sky-200/35 blur-3xl" />
      </div>

      <header className="relative z-10 flex h-16 items-center px-4">
        <button
          onClick={() => navigate(backTo)}
          className="mr-3 flex h-10 w-10 items-center justify-center rounded-full bg-white/62 text-slate-700 shadow-[0_10px_26px_rgba(15,23,42,0.07)] backdrop-blur-xl"
          type="button"
        >
          <ChevronLeft size={22} />
        </button>
        <div className="min-w-0 flex-1">
          <p className="truncate text-[16px] font-black tracking-[-0.03em] text-slate-900">{record.title}</p>
          <p className="mt-0.5 text-[11px] font-bold text-slate-400">{formatDate(record.scheduledAt)}</p>
        </div>
      </header>

      <div ref={scrollRef} className="relative z-10 flex-1 overflow-y-auto pb-24">
        <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={0} className="px-4">
          <div className="overflow-hidden rounded-[32px] border border-white/60 bg-white/54 p-4 shadow-[0_22px_54px_rgba(15,118,110,0.13)] backdrop-blur-xl">
            <div className="mb-4">
              <p className="text-[12px] font-black text-primary-700">{T.officialRecord}</p>
              <h1 className="mt-1 text-[25px] font-black leading-[1.12] tracking-[-0.055em] text-slate-950">{record.title}</h1>
            </div>
            <RecordLocationMap record={record} />
          </div>
        </motion.section>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={1} className="mt-4 grid grid-cols-3 gap-2.5 px-4">
          <MetricCard value={record.summary.collectedCount} label={T.collectedCount} tone="text-primary-700" />
          <MetricCard value={record.summary.participantCount} label={T.participants} tone="text-ocean-700" />
          <MetricCard value={uncollected} label={T.uncollected} tone="text-red-500" />
        </motion.div>

        {record.description && (
          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="mx-4 mt-4 rounded-[26px] border border-white/60 bg-white/62 p-5 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl"
          >
            <h3 className="mb-2 text-[15px] font-black text-slate-900">{T.descriptionTitle}</h3>
            <p className="whitespace-pre-line text-[13px] font-semibold leading-[1.8] text-slate-600">{record.description}</p>
          </motion.section>
        )}

        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="mx-4 mt-4 rounded-[30px] border border-white/60 bg-slate-900/90 p-5 shadow-[0_20px_54px_rgba(15,23,42,0.18)] backdrop-blur-xl"
        >
          <div className="mb-3">
            <p className="text-[12px] font-black text-red-300">{T.distribution}</p>
            <h2 className="mt-1 text-[23px] font-black tracking-[-0.055em] text-white">{T.distributionTitle}</h2>
          </div>

          {sortedTrash.length === 0 ? (
            <div className="rounded-[24px] bg-white/10 px-4 py-10 text-center text-[13px] font-bold text-slate-300">
              {T.emptyDistribution}
            </div>
          ) : (
            <TrashGravityDiagram
              items={sortedTrash}
              disposalReady={hasViewedPhoto && !selectedTrash}
              collectedCount={record.summary.collectedCount}
              onSelect={setSelectedTrash}
            />
          )}
        </motion.section>
      </div>

      <PhotoSheet
        record={record}
        selected={selectedTrash}
        onClose={() => {
          if (selectedTrash) setHasViewedPhoto(true)
          setSelectedTrash(null)
        }}
      />
    </div>
  )
}
