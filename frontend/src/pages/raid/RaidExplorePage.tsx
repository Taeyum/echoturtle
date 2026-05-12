import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, LocateFixed, MapPin, SlidersHorizontal, Users } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { buildRoute } from '@/constants/routes'
import type { PagedResponse, Raid } from '@/types'
import backgroundPng from '@/assets/background.png'

type SortMode = 'latest' | 'distance' | 'participants'

const PAGE_SIZE = 10

const API_SORT_BY_MODE = {
  latest: 'LATEST',
  distance: 'DISTANCE',
  participants: 'PARTICIPANTS',
} as const

const SORT_OPTIONS: Array<{ key: SortMode; label: string }> = [
  { key: 'latest', label: '최신순' },
  { key: 'distance', label: '거리순' },
  { key: 'participants', label: '참여자순' },
]

function formatDateTime(value: string) {
  const date = new Date(value)
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  const hour = `${date.getHours()}`.padStart(2, '0')
  const minute = `${date.getMinutes()}`.padStart(2, '0')
  return `${month}.${day} ${hour}:${minute}`
}

function distanceKm(from: { lat: number; lng: number }, to: { lat: number; lng: number }) {
  const earthRadiusKm = 6371
  const toRad = (degree: number) => (degree * Math.PI) / 180
  const dLat = toRad(to.lat - from.lat)
  const dLng = toRad(to.lng - from.lng)
  const lat1 = toRad(from.lat)
  const lat2 = toRad(to.lat)
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2)
  return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
}

function validLocation(raid: Raid) {
  return Number.isFinite(raid.lat) && Number.isFinite(raid.lng) && raid.lat !== 0 && raid.lng !== 0
}

export default function RaidExplorePage() {
  const navigate = useNavigate()
  const [sortMode, setSortMode] = useState<SortMode>('latest')
  const [page, setPage] = useState(0)
  const [myLocation, setMyLocation] = useState<{ lat: number; lng: number } | null>(null)
  const [locationRequested, setLocationRequested] = useState(false)

  const { data, isLoading } = useQuery<PagedResponse<Raid>>({
    queryKey: ['user-raids', 'explore', sortMode, myLocation?.lat, myLocation?.lng, page],
    queryFn: () =>
      raidApi.exploreCitizenRaids({
        sort: API_SORT_BY_MODE[sortMode],
        lat: sortMode === 'distance' ? myLocation?.lat : undefined,
        lng: sortMode === 'distance' ? myLocation?.lng : undefined,
        page,
        size: PAGE_SIZE,
      }),
  })

  const sortedRaids = useMemo(() => data?.items ?? [], [data?.items])
  const totalPages = data ? Math.max(1, Math.ceil(data.totalCount / data.size)) : 1
  const canGoPrev = page > 0
  const canGoNext = data?.hasNext ?? false

  const requestLocation = () => {
    setLocationRequested(true)
    setPage(0)
    if (!navigator.geolocation) return
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setMyLocation({ lat: position.coords.latitude, lng: position.coords.longitude })
      },
      () => {
        setMyLocation(null)
      },
      { enableHighAccuracy: true, timeout: 7000 },
    )
  }

  const handleSortChange = (next: SortMode) => {
    setSortMode(next)
    setPage(0)
    if (next === 'distance' && !myLocation) requestLocation()
  }

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.98) 0%, rgba(237,249,255,0.96) 38%, rgba(248,250,252,0.99) 100%), url(${backgroundPng})`,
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
          type="button"
          onClick={() => navigate(-1)}
          className="mr-3 flex h-10 w-10 items-center justify-center rounded-full bg-white/70 text-slate-700 shadow-[0_10px_26px_rgba(15,23,42,0.07)] backdrop-blur-xl"
        >
          <ArrowLeft size={20} />
        </button>
        <div className="min-w-0 flex-1">
          <p className="text-[18px] font-black tracking-[-0.03em] text-slate-900">에코 플로깅 전체 보기</p>
          <p className="mt-0.5 text-[11px] font-bold text-slate-400">원하는 기준으로 참여할 플로깅을 찾아보세요</p>
        </div>
      </header>

      <div className="relative z-10 px-4 pb-24">
        <div className="rounded-[24px] border border-white/55 bg-white/62 p-3 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <div className="mb-3 flex items-center gap-2 px-1">
            <SlidersHorizontal size={16} className="text-primary-700" />
            <p className="text-[13px] font-black text-slate-900">정렬</p>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {SORT_OPTIONS.map((option) => (
              <button
                key={option.key}
                type="button"
                onClick={() => handleSortChange(option.key)}
                className={`rounded-[16px] px-3 py-2.5 text-[12px] font-black transition-all ${
                  sortMode === option.key
                    ? 'bg-slate-900 text-white shadow-[0_12px_26px_rgba(15,23,42,0.16)]'
                    : 'bg-white/70 text-slate-500'
                }`}
              >
                {option.label}
              </button>
            ))}
          </div>
          {sortMode === 'distance' && !myLocation && locationRequested && (
            <button
              type="button"
              onClick={requestLocation}
              className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-[16px] bg-primary-50 px-3 py-2 text-[12px] font-black text-primary-700"
            >
              <LocateFixed size={14} />
              위치 권한을 허용하면 거리순으로 볼 수 있어요
            </button>
          )}
        </div>

        <div className="mt-4 space-y-2.5">
          {isLoading ? (
            [0, 1, 2].map((index) => (
              <div key={index} className="h-[118px] animate-pulse rounded-[22px] border border-white/45 bg-white/58 backdrop-blur-md" />
            ))
          ) : sortedRaids.length === 0 ? (
            <div className="rounded-[26px] border border-white/55 bg-white/62 px-6 py-16 text-center shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
              <p className="text-[14px] font-black text-slate-600">참여할 수 있는 에코 플로깅이 없어요</p>
              <p className="mt-1 text-[12px] font-semibold text-slate-400">새로운 플로깅이 열리면 여기에서 확인할 수 있어요</p>
            </div>
          ) : (
            sortedRaids.map((raid) => {
              const distance = myLocation && validLocation(raid) ? distanceKm(myLocation, raid) : null
              return (
                <button
                  key={raid.raidId}
                  type="button"
                  onClick={() => navigate(buildRoute.raidDetail(raid.raidId))}
                  className="w-full rounded-[22px] border border-white/55 bg-white/66 p-4 text-left shadow-[0_14px_34px_rgba(15,23,42,0.07)] backdrop-blur-xl active:scale-[0.985]"
                >
                  <div className="mb-2 flex items-center gap-2">
                    <span className={`rounded-full px-2.5 py-1 text-[10px] font-black ${
                      raid.status === 'ACTIVE' ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'
                    }`}>
                      {raid.status === 'ACTIVE' ? '진행 중' : '예정'}
                    </span>
                    <span className="ml-auto text-[10px] font-bold text-slate-400">{formatDateTime(raid.scheduledAt)}</span>
                  </div>
                  <p className="truncate text-[15px] font-black tracking-[-0.03em] text-slate-900">{raid.title}</p>
                  <p className="mt-1 flex min-w-0 items-center gap-1 text-[11px] font-bold text-slate-500">
                    <MapPin size={12} className="shrink-0" />
                    <span className="truncate">{raid.location}</span>
                  </p>
                  <div className="mt-3 flex items-center gap-2">
                    <span className="inline-flex items-center gap-1 rounded-full bg-primary-50 px-2.5 py-1 text-[11px] font-black text-primary-700">
                      <Users size={12} />
                      {raid.participantCount}/{raid.targetCount}
                    </span>
                    {distance != null && (
                      <span className="rounded-full bg-sky-50 px-2.5 py-1 text-[11px] font-black text-sky-700">
                        {distance < 1 ? `${Math.round(distance * 1000)}m` : `${distance.toFixed(1)}km`}
                      </span>
                    )}
                  </div>
                </button>
              )
            })
          )}
        </div>

        {data && data.totalCount > PAGE_SIZE && (
          <div className="mt-4 flex items-center justify-between rounded-[20px] border border-white/55 bg-white/62 px-3 py-3 shadow-[0_12px_28px_rgba(15,23,42,0.06)] backdrop-blur-xl">
            <button
              type="button"
              onClick={() => setPage((current) => Math.max(0, current - 1))}
              disabled={!canGoPrev}
              className="rounded-[14px] bg-white/75 px-4 py-2 text-[12px] font-black text-slate-700 disabled:opacity-35"
            >
              이전
            </button>
            <span className="text-[12px] font-black text-slate-500">
              {page + 1} / {totalPages}
            </span>
            <button
              type="button"
              onClick={() => setPage((current) => current + 1)}
              disabled={!canGoNext}
              className="rounded-[14px] bg-slate-900 px-4 py-2 text-[12px] font-black text-white disabled:bg-slate-200 disabled:text-slate-400"
            >
              다음
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
