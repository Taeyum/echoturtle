import { useEffect, useMemo, useState } from 'react'
import { geoContains, geoMercator, geoPath } from 'd3-geo'
import { feature } from 'topojson-client'
import { ArrowLeft, List, MapPinned } from 'lucide-react'
import type { Raid } from '@/types'

type GeoFeature = {
  type: 'Feature'
  properties: {
    code: string
    name?: string
    name_eng?: string
  }
  geometry: unknown
}

type Topology = {
  objects: Record<string, unknown>
}

type RegionCount = {
  code: string
  count: number
  raids: Raid[]
}

type Props = {
  raids: Raid[]
  isLoading?: boolean
  onOpenRaid: (raid: Raid) => void
}

const MAP_LIST_PAGE_SIZE = 5

const SIDO_LABELS: Record<string, string> = {
  '11': '\uc11c\uc6b8',
  '21': '\ubd80\uc0b0',
  '22': '\ub300\uad6c',
  '23': '\uc778\ucc9c',
  '24': '\uad11\uc8fc',
  '25': '\ub300\uc804',
  '26': '\uc6b8\uc0b0',
  '29': '\uc138\uc885',
  '31': '\uacbd\uae30',
  '32': '\uac15\uc6d0',
  '33': '\ucda9\ubd81',
  '34': '\ucda9\ub0a8',
  '35': '\uc804\ubd81',
  '36': '\uc804\ub0a8',
  '37': '\uacbd\ubd81',
  '38': '\uacbd\ub0a8',
  '39': '\uc81c\uc8fc',
}

const T = {
  title: '\ud50c\ub85c\uae45 \uc9c0\ub3c4',
  subtitle: '\uc9c0\ub3c4\uc5d0\uc11c \uc5d0\ucf54 \ud50c\ub85c\uae45\uc744 \ucc3e\uc544\ubcf4\uc138\uc694',
  sidoMode: '\uc2dc\ub3c4\ubcc4',
  sigunguMode: '\uc2dc\uad70\uad6c\ubcc4',
  listTitle: '\ud50c\ub85c\uae45',
  empty: '\uc9c0\ub3c4\uc5d0 \ud45c\uc2dc\ud560 \uc5d0\ucf54 \ud50c\ub85c\uae45\uc774 \uc5c6\uc5b4\uc694',
  loading: '\uc9c0\ub3c4\ub97c \ubd88\ub7ec\uc624\ub294 \uc911',
  back: '\uc804\uccb4 \uc9c0\ub3c4',
  countUnit: '\uac74',
  openDetail: '\uc0c1\uc138 \ubcf4\uae30',
} as const

function objectName(topology: Topology) {
  return Object.keys(topology.objects)[0]
}

async function loadFeatures(path: string): Promise<GeoFeature[]> {
  const response = await fetch(path)
  const topology = (await response.json()) as Topology
  const collection = feature(topology as never, topology.objects[objectName(topology)] as never) as unknown as {
    features: GeoFeature[]
  }
  return collection.features
}

function isValidPoint(raid: Raid) {
  return Number.isFinite(raid.lat) && Number.isFinite(raid.lng) && raid.lat !== 0 && raid.lng !== 0
}

function findContainingFeature(features: GeoFeature[], raid: Raid) {
  if (!isValidPoint(raid)) return null
  const point: [number, number] = [raid.lng, raid.lat]
  return features.find((item) => geoContains(item as never, point)) ?? null
}

function buildCounts(features: GeoFeature[], raids: Raid[]) {
  const countMap = new Map<string, RegionCount>()

  raids.forEach((raid) => {
    const region = findContainingFeature(features, raid)
    if (!region) return
    const code = region.properties.code
    const current = countMap.get(code) ?? { code, count: 0, raids: [] }
    current.count += 1
    current.raids.push(raid)
    countMap.set(code, current)
  })

  return countMap
}

function normalizeKoreanName(value?: string) {
  if (!value) return undefined
  if (/[가-힣]/.test(value)) return value

  try {
    const bytes = Uint8Array.from(Array.from(value, (char) => char.charCodeAt(0) & 0xff))
    const decoded = new TextDecoder('utf-8').decode(bytes)
    return /[가-힣]/.test(decoded) ? decoded : value
  } catch {
    return value
  }
}

function regionLabel(feature: GeoFeature, level: 'sido' | 'sigungu') {
  const name = normalizeKoreanName(feature.properties.name)
  if (level === 'sido') return SIDO_LABELS[feature.properties.code] ?? name ?? feature.properties.name_eng ?? feature.properties.code
  return name ?? feature.properties.name_eng ?? feature.properties.code
}

function markerLabel(label: string, level: 'sido' | 'sigungu') {
  if (level === 'sido' || label.length <= 4) return label
  return `${label.slice(0, 4)}…`
}

function markerVisual(count: number, maxCount: number, level: 'sido' | 'sigungu') {
  const scaleMax = Math.max(maxCount, 5)
  const intensity = Math.min(1, Math.log1p(count) / Math.log1p(scaleMax))
  const mix = (from: number, to: number) => Math.round(from + (to - from) * intensity)
  const r = mix(110, 4)
  const g = mix(231, 120)
  const b = mix(183, 87)
  const alpha = 0.54 + intensity * 0.38
  const radiusBase = level === 'sido' ? 18 : 20
  const radius = radiusBase + Math.min(6, Math.floor(Math.log2(count + 1) * 2))
  const lightText = intensity >= 0.55

  return {
    radius,
    fill: `rgba(${r}, ${g}, ${b}, ${alpha.toFixed(2)})`,
    text: lightText ? 'fill-white' : 'fill-emerald-950',
    subText: lightText ? 'fill-emerald-50' : 'fill-emerald-900',
  }
}

function buildMarkerOffsets(markers: Array<{ code: string; x: number; y: number }>, level: 'sido' | 'sigungu') {
  const minDistance = level === 'sido' ? 38 : 44
  const spread = level === 'sido' ? 22 : 26
  const remaining = new Set(markers.map((marker) => marker.code))
  const offsets = new Map<string, { dx: number; dy: number }>()

  markers.forEach((seed) => {
    if (!remaining.has(seed.code)) return
    const cluster = markers
      .filter((marker) => remaining.has(marker.code) && Math.hypot(marker.x - seed.x, marker.y - seed.y) < minDistance)
      .sort((a, b) => a.code.localeCompare(b.code))

    cluster.forEach((marker) => remaining.delete(marker.code))
    if (cluster.length <= 1) {
      offsets.set(seed.code, { dx: 0, dy: 0 })
      return
    }

    cluster.forEach((marker, index) => {
      const angle = -Math.PI / 2 + (Math.PI * 2 * index) / cluster.length
      offsets.set(marker.code, {
        dx: Math.cos(angle) * spread,
        dy: Math.sin(angle) * spread,
      })
    })
  })

  return offsets
}

export default function PloggingLocationMap({ raids, isLoading, onOpenRaid }: Props) {
  const [sidoFeatures, setSidoFeatures] = useState<GeoFeature[]>([])
  const [sigunguFeatures, setSigunguFeatures] = useState<GeoFeature[]>([])
  const [selectedSido, setSelectedSido] = useState<GeoFeature | null>(null)
  const [selectedSigungu, setSelectedSigungu] = useState<GeoFeature | null>(null)
  const [mapFailed, setMapFailed] = useState(false)
  const [listPage, setListPage] = useState(0)

  useEffect(() => {
    let disposed = false
    Promise.all([
      loadFeatures('/maps/korea-sido.topo.json'),
      loadFeatures('/maps/korea-sigungu.topo.json'),
    ])
      .then(([sido, sigungu]) => {
        if (disposed) return
        setSidoFeatures(sido)
        setSigunguFeatures(sigungu)
      })
      .catch(() => {
        if (!disposed) setMapFailed(true)
      })

    return () => {
      disposed = true
    }
  }, [])

  const visibleRaids = useMemo(() => raids.filter(isValidPoint), [raids])
  const sidoCounts = useMemo(() => buildCounts(sidoFeatures, visibleRaids), [sidoFeatures, visibleRaids])
  const selectedSidoCode = selectedSido?.properties.code
  const activeSigunguFeatures = useMemo(
    () => sigunguFeatures.filter((item) => !selectedSidoCode || item.properties.code.startsWith(selectedSidoCode)),
    [selectedSidoCode, sigunguFeatures],
  )
  const sigunguCounts = useMemo(
    () => buildCounts(activeSigunguFeatures, selectedSidoCode ? (sidoCounts.get(selectedSidoCode)?.raids ?? []) : visibleRaids),
    [activeSigunguFeatures, selectedSidoCode, sidoCounts, visibleRaids],
  )
  const selectedRaids = selectedSigungu ? (sigunguCounts.get(selectedSigungu.properties.code)?.raids ?? []) : []
  const selectedListTotalPages = Math.max(1, Math.ceil(selectedRaids.length / MAP_LIST_PAGE_SIZE))
  const visibleSelectedRaids = selectedRaids.slice(
    listPage * MAP_LIST_PAGE_SIZE,
    listPage * MAP_LIST_PAGE_SIZE + MAP_LIST_PAGE_SIZE,
  )
  const mapFeatures = selectedSido ? activeSigunguFeatures : sidoFeatures
  const regionCounts = selectedSido ? sigunguCounts : sidoCounts
  const maxRegionCount = Math.max(...Array.from(regionCounts.values()).map((item) => item.count), 0)
  const level = selectedSido ? 'sigungu' : 'sido'
  const totalCount = Array.from(sidoCounts.values()).reduce((sum, item) => sum + item.count, 0)

  const projection = useMemo(() => {
    if (mapFeatures.length === 0) return null
    const projectionBase = geoMercator()
    projectionBase.fitExtent(
      [
        [6, 6],
        [354, 330],
      ],
      {
        type: 'FeatureCollection',
        features: mapFeatures,
      } as never,
    )
    return projectionBase
  }, [mapFeatures])
  const path = useMemo(() => (projection ? geoPath(projection) : null), [projection])
  const markerPlacements = useMemo(() => {
    if (!path) return []
    const markers = mapFeatures
      .map((item) => {
        const count = regionCounts.get(item.properties.code)?.count ?? 0
        if (count === 0) return null
        const [x, y] = path.centroid(item as never)
        return {
          item,
          code: item.properties.code,
          count,
          label: regionLabel(item, level),
          x,
          y,
        }
      })
      .filter((item): item is NonNullable<typeof item> => item !== null)
    const offsets = buildMarkerOffsets(markers, level)

    return markers
      .map((marker) => ({
        ...marker,
        offset: offsets.get(marker.code) ?? { dx: 0, dy: 0 },
        visual: markerVisual(marker.count, maxRegionCount, level),
      }))
      .sort((a, b) => a.count - b.count)
  }, [level, mapFeatures, maxRegionCount, path, regionCounts])

  useEffect(() => {
    setListPage((current) => Math.min(current, selectedListTotalPages - 1))
  }, [selectedListTotalPages])

  const resetToSido = () => {
    setSelectedSido(null)
    setSelectedSigungu(null)
    setListPage(0)
  }

  const handleFeatureClick = (item: GeoFeature) => {
    const count = regionCounts.get(item.properties.code)?.count ?? 0
    if (count === 0) return
    if (!selectedSido) {
      setSelectedSido(item)
      setSelectedSigungu(null)
      return
    }
    setSelectedSigungu(item)
    setListPage(0)
  }

  return (
    <section className="relative z-10 mx-4 mt-4 overflow-hidden rounded-[26px] border border-white/55 bg-white/62 p-4 shadow-[0_18px_48px_rgba(15,118,110,0.11)] backdrop-blur-xl">
      <div className="mb-3 flex items-start justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <MapPinned size={17} className="text-primary-700" />
            <p className="text-[14px] font-black text-slate-900">{T.title}</p>
          </div>
          <p className="mt-1 text-[11px] font-bold leading-relaxed text-slate-400">{T.subtitle}</p>
        </div>
        <span className="shrink-0 rounded-full bg-primary-50 px-3 py-1 text-[11px] font-black text-primary-700">
          {totalCount}
          {T.countUnit}
        </span>
      </div>

      <div className="mb-3 flex items-center justify-between">
        <p className="text-[12px] font-black text-slate-600">
          {selectedSido ? `${regionLabel(selectedSido, 'sido')} ${T.sigunguMode}` : T.sidoMode}
        </p>
        {selectedSido && (
          <button
            type="button"
            onClick={resetToSido}
            className="flex items-center gap-1 rounded-full bg-slate-900 px-3 py-1.5 text-[11px] font-black text-white active:scale-95"
          >
            <ArrowLeft size={12} />
            {T.back}
          </button>
        )}
      </div>

      <div className="relative h-[330px] overflow-hidden rounded-[22px] bg-gradient-to-b from-sky-50 to-emerald-50">
        {isLoading || (!mapFailed && !path) ? (
          <div className="flex h-full items-center justify-center text-[13px] font-black text-slate-400">{T.loading}</div>
        ) : mapFailed ? (
          <div className="flex h-full items-center justify-center text-[13px] font-black text-red-400">Map load failed</div>
        ) : visibleRaids.length === 0 ? (
          <div className="flex h-full items-center justify-center px-5 text-center text-[13px] font-black text-slate-400">{T.empty}</div>
        ) : (
          <svg viewBox="0 0 360 336" className="h-full w-full">
            <defs>
              <filter id="region-count-shadow" x="-40%" y="-40%" width="180%" height="180%">
                <feDropShadow dx="0" dy="7" stdDeviation="5" floodColor="#0f172a" floodOpacity="0.16" />
              </filter>
            </defs>
            {mapFeatures.map((item) => {
              const count = regionCounts.get(item.properties.code)?.count ?? 0
              const selected = selectedSigungu?.properties.code === item.properties.code
              return (
                <path
                  key={item.properties.code}
                  d={path?.(item as never) ?? ''}
                  role="button"
                  tabIndex={count > 0 ? 0 : -1}
                  onClick={() => handleFeatureClick(item)}
                  className={`outline-none transition-colors duration-200 ${
                    count > 0 ? 'cursor-pointer fill-emerald-400 stroke-emerald-100 hover:fill-primary-500' : 'fill-slate-100 stroke-slate-400'
                  } ${selected ? 'fill-primary-600 stroke-white' : ''}`}
                  strokeWidth={selected ? 1.55 : count > 0 ? 1.15 : 0.95}
                />
              )
            })}
            {markerPlacements.map(({ item, code, count, label, x, y, offset, visual }) => {
              const displayLabel = markerLabel(label, level)
              return (
                <g
                  key={`${code}-count`}
                  role="button"
                  tabIndex={0}
                  transform={`translate(${x + offset.dx} ${y + offset.dy})`}
                  onClick={() => handleFeatureClick(item)}
                  className="cursor-pointer"
                  filter="url(#region-count-shadow)"
                >
                  {offset.dx !== 0 || offset.dy !== 0 ? (
                    <line
                      x1={-offset.dx * 0.62}
                      y1={-offset.dy * 0.62}
                      x2={-offset.dx * 0.18}
                      y2={-offset.dy * 0.18}
                      className="stroke-emerald-700/25"
                      strokeWidth={1.2}
                      strokeLinecap="round"
                    />
                  ) : null}
                  <circle r={visual.radius} className="stroke-white/90" style={{ fill: visual.fill }} strokeWidth={1.7} />
                  <text y={-4} textAnchor="middle" className={`${visual.text} ${level === 'sido' ? 'text-[11px]' : 'text-[12px]'} font-black`}>
                    {count}
                  </text>
                  <text y={11} textAnchor="middle" className={`${visual.subText} ${level === 'sido' ? 'text-[7px]' : 'text-[6px]'} font-black`}>
                    {displayLabel}
                  </text>
                </g>
              )
            })}
          </svg>
        )}
      </div>

      {selectedSigungu && (
        <div className="mt-3 rounded-[20px] bg-white/78 p-3 shadow-[0_10px_24px_rgba(15,23,42,0.06)]">
          <div className="mb-2 flex items-center justify-between">
            <p className="flex items-center gap-1.5 text-[13px] font-black text-slate-900">
              <List size={15} className="text-primary-700" />
              {regionLabel(selectedSigungu, 'sigungu')} {T.listTitle}
            </p>
            <span className="text-[11px] font-black text-primary-700">
              {selectedRaids.length}
              {T.countUnit}
            </span>
          </div>
          <div className="max-h-[260px] space-y-2 overflow-y-auto pr-1">
            {visibleSelectedRaids.map((raid) => (
              <button
                key={raid.raidId}
                type="button"
                onClick={() => onOpenRaid(raid)}
                className="w-full rounded-[16px] bg-slate-50 px-3 py-3 text-left active:scale-[0.99]"
              >
                <p className="truncate text-[13px] font-black text-slate-900">{raid.title}</p>
                <p className="mt-1 truncate text-[11px] font-bold text-slate-400">{raid.location}</p>
                <div className="mt-2 flex items-center justify-between text-[10px] font-black">
                  <span className="rounded-full bg-primary-50 px-2 py-1 text-primary-700">
                    {raid.status === 'ACTIVE' ? '\uc9c4\ud589 \uc911' : '\uc608\uc815'}
                  </span>
                  <span className="text-slate-400">{T.openDetail}</span>
                </div>
              </button>
            ))}
          </div>
          {selectedRaids.length > MAP_LIST_PAGE_SIZE && (
            <div className="mt-3 flex items-center justify-between">
              <button
                type="button"
                onClick={() => setListPage((current) => Math.max(0, current - 1))}
                disabled={listPage === 0}
                className="rounded-[13px] bg-slate-100 px-3 py-2 text-[11px] font-black text-slate-600 disabled:opacity-35"
              >
                이전
              </button>
              <span className="text-[11px] font-black text-slate-400">
                {listPage + 1} / {selectedListTotalPages}
              </span>
              <button
                type="button"
                onClick={() => setListPage((current) => Math.min(selectedListTotalPages - 1, current + 1))}
                disabled={listPage + 1 >= selectedListTotalPages}
                className="rounded-[13px] bg-slate-900 px-3 py-2 text-[11px] font-black text-white disabled:bg-slate-100 disabled:text-slate-400"
              >
                다음
              </button>
            </div>
          )}
        </div>
      )}
    </section>
  )
}
