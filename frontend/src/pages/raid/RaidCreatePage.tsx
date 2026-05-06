import { useState, useRef, useEffect } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, MapPin } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { userApi } from '@/api/user'
import { ROUTES, buildRoute } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import { useAuthStore } from '@/stores/useAuthStore'
import { fromLocalDateTimeInputValue, toLocalDateTimeInputValue } from '@/utils/format'
import { isKakaoKeySet, loadKakaoMapSDK } from '@/utils/kakaoMap'
import backgroundPng from '@/assets/background.png'
import type { PagedResponse, Raid, UserProfileResponse } from '@/types'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.06, duration: 0.4 },
  }),
}

interface KakaoPlaceResult {
  place_name: string
  road_address_name: string
  address_name: string
  x: string
  y: string
}

interface SelectedPlace {
  name: string
  lat: number
  lng: number
}

function prependRaidToPage(
  current: PagedResponse<Raid> | undefined,
  nextRaid: Raid,
): PagedResponse<Raid> | undefined {
  if (!current) return current

  const items = [nextRaid, ...current.items.filter((item) => item.raidId !== nextRaid.raidId)]
  const trimmedItems = items.slice(0, current.size)
  const totalCount = current.items.some((item) => item.raidId === nextRaid.raidId)
    ? current.totalCount
    : current.totalCount + 1

  return {
    ...current,
    items: trimmedItems,
    totalCount,
  }
}

interface DraggableMap {
  getCenter: () => {
    getLat: () => number
    getLng: () => number
  }
}

function LocationSearch({
  selected,
  onSelect,
}: {
  selected: SelectedPlace | null
  onSelect: (place: SelectedPlace | null) => void
}) {
  const [query, setQuery] = useState(selected?.name ?? '')
  const [results, setResults] = useState<KakaoPlaceResult[]>([])
  const [searching, setSearching] = useState(false)
  const [open, setOpen] = useState(false)
  const hasKey = isKakaoKeySet()
  const mapContainerRef = useRef<HTMLDivElement>(null)
  const mapRef = useRef<DraggableMap | null>(null)
  const onSelectRef = useRef(onSelect)
  onSelectRef.current = onSelect

  useEffect(() => {
    if (!selected || !mapContainerRef.current) return

    loadKakaoMapSDK().then(() => {
      if (!mapContainerRef.current) return
      const position = new window.kakao.maps.LatLng(selected.lat, selected.lng)

      mapRef.current = new window.kakao.maps.Map(mapContainerRef.current, {
        center: position,
        level: 4,
        draggable: true,
        scrollwheel: false,
      })

      const map = mapRef.current
      if (!map) return
      window.kakao.maps.event.addListener(map, 'dragend', () => {
        const center = map.getCenter()
        onSelectRef.current({
          name: selected.name,
          lat: center.getLat(),
          lng: center.getLng(),
        })
      })
    }).catch(() => {})
  // selected.name이 바뀔 때만 지도 재초기화
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selected?.name])

  useEffect(() => {
    if (!selected) mapRef.current = null
  }, [selected])

  async function search() {
    if (!query.trim() || !hasKey) return
    setSearching(true)
    try {
      await loadKakaoMapSDK()
      const ps = new window.kakao.maps.services.Places()
      ps.keywordSearch(query.trim(), (data: KakaoPlaceResult[], status: string) => {
        setSearching(false)
        if (status === window.kakao.maps.services.Status.OK) {
          setResults(data.slice(0, 6))
          setOpen(true)
        } else {
          setResults([])
          setOpen(false)
        }
      })
    } catch (err) {
      console.error('[LocationSearch] 검색 실패:', err)
      setSearching(false)
    }
  }

  function select(place: KakaoPlaceResult) {
    const p: SelectedPlace = {
      name: place.place_name,
      lat: parseFloat(place.y),
      lng: parseFloat(place.x),
    }
    onSelect(p)
    setQuery(place.place_name)
    setOpen(false)
    setResults([])
  }

  return (
    <div className="relative">
      <div className="flex gap-2">
        <input
          id="location-search"
          name="locationSearch"
          type="text"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value)
            if (selected) onSelect(null)
          }}
          onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); void search() } }}
          placeholder={hasKey ? '장소명으로 검색 (예: 광안리 해수욕장)' : '카카오 지도 API 키 미설정'}
          disabled={!hasKey}
          className="flex-1 rounded-2xl border border-white/45 bg-white/70 px-3.5 py-3 text-[13px] font-semibold text-gray-900 outline-none backdrop-blur-md transition-colors focus:border-primary-400 disabled:opacity-50"
        />
        <button
          type="button"
          onClick={() => void search()}
          disabled={!hasKey || !query.trim() || searching}
          className="rounded-2xl border border-white/45 bg-white/70 px-4 py-3 text-[12px] font-bold text-gray-600 backdrop-blur-md disabled:opacity-40"
        >
          {searching ? '...' : '검색'}
        </button>
      </div>

      {open && results.length > 0 && (
        <ul className="absolute left-0 right-0 top-full z-50 mt-1 overflow-hidden rounded-2xl border border-gray-100 bg-white shadow-lg">
          {results.map((place) => (
            <li key={`${place.place_name}-${place.x}-${place.y}`}>
              <button
                type="button"
                onClick={() => select(place)}
                className="w-full border-b border-gray-100 px-4 py-3 text-left transition-colors last:border-0 hover:bg-gray-50"
              >
                <p className="text-[13px] font-bold text-gray-900">{place.place_name}</p>
                <p className="mt-0.5 text-[11px] text-gray-400">
                  {place.road_address_name || place.address_name}
                </p>
              </button>
            </li>
          ))}
        </ul>
      )}

      {selected && (
        <div className="mt-2 overflow-hidden rounded-2xl border border-emerald-100">
          <div className="relative">
            <div ref={mapContainerRef} className="h-[180px] w-full" />
            {/* 카카오택시 스타일 고정 핀 */}
            <div className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center">
              <MapPin
                size={36}
                className="text-primary-500 drop-shadow-lg"
                style={{ marginTop: '-36px' }}
                fill="#10b981"
                strokeWidth={1.5}
              />
            </div>
            <p className="pointer-events-none absolute bottom-2 left-1/2 z-10 -translate-x-1/2 rounded-full bg-black/50 px-2.5 py-0.5 text-[10px] font-semibold text-white whitespace-nowrap">
              드래그해서 위치 조정
            </p>
          </div>
          <div className="flex items-center justify-between bg-emerald-50/80 px-3 py-2">
            <p className="text-[11px] font-bold text-emerald-700 truncate">{selected.name}</p>
            <button
              type="button"
              onClick={() => { onSelect(null); setQuery('') }}
              className="ml-2 shrink-0 text-[10px] font-semibold text-gray-400 hover:text-gray-600"
            >
              변경
            </button>
          </div>
        </div>
      )}

      {!hasKey && (
        <p className="mt-1 text-[10px] font-semibold text-gray-400">
          카카오 지도 API 키가 설정되면 장소 검색이 활성화됩니다.
        </p>
      )}
    </div>
  )
}

export default function RaidCreatePage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { id } = useParams<{ id: string }>()
  const [searchParams] = useSearchParams()
  const isOfficial = searchParams.get('type') === 'OFFICIAL'
  const isEditMode = !!id
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const storedUserRole = useAuthStore((s) => s.user?.role)
  const { data: currentUserProfile } = useQuery<UserProfileResponse>({
    queryKey: ['user', 'me'],
    queryFn: () => userApi.getMe().then((r) => r.data),
    enabled: isLoggedIn,
    staleTime: 30_000,
  })
  const effectiveUserRole = currentUserProfile?.role ?? storedUserRole ?? null
  const canCreateOfficial = effectiveUserRole === 'ADMIN' || effectiveUserRole === 'SUPER_ADMIN'
  const currentUserId = currentUserProfile?.id ?? null

  const [title, setTitle] = useState<string | null>(null)
  const [startAt, setStartAt] = useState<string | null>(null)
  const [endAt, setEndAt] = useState<string | null>(null)
  const [selectedPlace, setSelectedPlace] = useState<SelectedPlace | null | undefined>(undefined)
  const [target, setTarget] = useState<number | null>(null)
  const [description, setDescription] = useState<string | null>(null)
  const [showSuccess, setShowSuccess] = useState(false)
  const [showDateError, setShowDateError] = useState(false)

  const { data: editingRaid } = useQuery({
    queryKey: ['raid', id, 'edit'],
    queryFn: () => raidApi.getDetail(id!).then((r) => r.data),
    enabled: isEditMode,
  })

  useEffect(() => {
    if (!isEditMode || !editingRaid || !currentUserId) return
    if (editingRaid.hostUserId !== currentUserId) {
      navigate(buildRoute.raidDetail(editingRaid.raidId), { replace: true })
    }
  }, [currentUserId, editingRaid, isEditMode, navigate])

  useEffect(() => {
    if (!isOfficial || canCreateOfficial) return
    navigate(ROUTES.RAID, { replace: true })
  }, [canCreateOfficial, isOfficial, navigate])

  const resolvedTitle = title ?? editingRaid?.title ?? ''
  const resolvedStartAt = startAt ?? (editingRaid?.scheduledAt ? toLocalDateTimeInputValue(editingRaid.scheduledAt) : '')
  const resolvedEndAt = endAt ?? (editingRaid?.endsAt ? toLocalDateTimeInputValue(editingRaid.endsAt) : '')
  const resolvedSelectedPlace = selectedPlace !== undefined
    ? selectedPlace
    : editingRaid
      ? {
          name: editingRaid.location,
          lat: editingRaid.lat,
          lng: editingRaid.lng,
        }
      : null
  const resolvedTarget = target ?? editingRaid?.targetCount ?? 20
  const resolvedDescription = description ?? editingRaid?.description ?? ''

  const isValid = resolvedTitle.trim() && resolvedStartAt && resolvedEndAt && resolvedSelectedPlace && resolvedDescription.trim()

  const createMutation = useMutation({
    mutationFn: () => {
      if (!resolvedSelectedPlace) throw new Error('place required')
      const baseBody = {
        title: resolvedTitle.trim(),
        description: resolvedDescription.trim(),
        locationName: resolvedSelectedPlace.name,
        locationLat: resolvedSelectedPlace.lat,
        locationLng: resolvedSelectedPlace.lng,
        capacity: resolvedTarget,
      }

      if (isEditMode) {
        const body: {
          title: string
          description: string
          locationName: string
          locationLat: number
          locationLng: number
          scheduledAt?: string
          endAt?: string
          capacity: number
        } = { ...baseBody }
        // edit 모드에서 사용자가 변경하지 않은 날짜는 omit → 백엔드 null = 기존값 유지
        // 과거 scheduledAt을 가진 지연된 레이드를 수정할 때 @Future 400을 피함
        if (startAt !== null) {
          body.scheduledAt = fromLocalDateTimeInputValue(resolvedStartAt)
        }
        if (endAt !== null) {
          body.endAt = fromLocalDateTimeInputValue(resolvedEndAt)
        }
        return raidApi.updateRaid(id!, body)
      }

      const body: {
        title: string
        description: string
        locationName: string
        locationLat: number
        locationLng: number
        scheduledAt: string
        endAt: string
        capacity: number
      } = {
        ...baseBody,
        scheduledAt: fromLocalDateTimeInputValue(resolvedStartAt),
        endAt: fromLocalDateTimeInputValue(resolvedEndAt),
      }
      return isOfficial ? raidApi.createOfficialRaid(body) : raidApi.createUserRaid(body)
    },
    onSuccess: (response) => {
      const createdRaid = response.data

      const refreshRaidLists = () => {
        if (createdRaid.raidType === 'OFFICIAL') {
          queryClient.setQueryData<PagedResponse<Raid> | undefined>(
            ['raids', 'all'],
            (current) => prependRaidToPage(current, createdRaid),
          )
        } else {
          queryClient.setQueryData<PagedResponse<Raid> | undefined>(
            ['user-raids', 'all'],
            (current) => prependRaidToPage(current, createdRaid),
          )
          queryClient.setQueryData<PagedResponse<Raid> | undefined>(
            ['me', 'created-raids'],
            (current) => prependRaidToPage(current, createdRaid),
          )
        }

        void queryClient.invalidateQueries({ queryKey: ['raids'] })
        void queryClient.invalidateQueries({ queryKey: ['user-raids'] })
        void queryClient.invalidateQueries({ queryKey: ['me', 'created-raids'] })
        void queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
        void queryClient.invalidateQueries({ queryKey: ['home', 'active'] })
      }

      refreshRaidLists()

      if (isEditMode) {
        void queryClient.invalidateQueries({ queryKey: ['raid', id] })
        navigate(buildRoute.raidDetail(createdRaid.raidId))
        return
      }
      setShowSuccess(true)
    },
  })

  if (isEditMode && !editingRaid) {
    return (
      <div
        className="flex min-h-full flex-col animate-pulse bg-[#eef9f5]"
        style={{
          backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
          backgroundSize: 'cover',
          backgroundPosition: 'center top',
        }}
      >
        <div className="h-14 border-b border-white/35 bg-white/70" />
        <div className="space-y-3 px-4 py-5">
          <div className="h-20 rounded-[20px] bg-white/55" />
          <div className="h-24 rounded-[20px] bg-white/55" />
          <div className="h-16 rounded-[20px] bg-white/55" />
          <div className="h-32 rounded-[20px] bg-white/55" />
        </div>
      </div>
    )
  }

  if (isOfficial && !canCreateOfficial) {
    return (
      <div
        className="flex min-h-full flex-col bg-[#eef9f5]"
        style={{
          backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
          backgroundSize: 'cover',
          backgroundPosition: 'center top',
        }}
      >
        <header className="relative z-10 flex h-14 items-center border-b border-white/35 bg-white/70 px-4 backdrop-blur-xl shadow-[0_8px_24px_rgba(15,23,42,0.06)]">
          <button onClick={() => navigate(-1)} className="mr-3">
            <ChevronLeft size={22} className="text-gray-600" />
          </button>
          <h1 className="text-[15px] font-extrabold text-gray-900">거북이 클린업 만들기</h1>
        </header>
        <div className="flex flex-1 items-center justify-center px-4">
          <div className="w-full max-w-[360px] rounded-[28px] border border-white/45 bg-white/72 p-6 text-center shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl">
            <p className="text-[16px] font-extrabold text-slate-900">관리자 권한이 필요해요</p>
            <p className="mt-2 text-[13px] font-medium leading-relaxed text-slate-500">
              거북이 클린업 생성은 관리자 이상 계정만 사용할 수 있어요.
            </p>
            <button
              type="button"
              onClick={() => navigate(ROUTES.RAID, { replace: true })}
              className="mt-5 w-full rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 py-3 text-[13px] font-bold text-white shadow-[0_12px_28px_rgba(16,185,129,0.2)]"
            >
              클린업 목록으로 돌아가기
            </button>
          </div>
        </div>
      </div>
    )
  }

  function handleSubmit() {
    if (!isValid || createMutation.isPending) return
    if (!isEditMode && new Date(resolvedStartAt) <= new Date()) {
      setShowDateError(true)
      return
    }
    if (new Date(resolvedEndAt) <= new Date(resolvedStartAt)) {
      setShowDateError(true)
      return
    }
    createMutation.mutate()
  }

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(244,255,251,0.96) 0%, rgba(237,249,255,0.96) 30%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-24 left-1/2 h-64 w-64 -translate-x-1/2 rounded-full bg-white/45 blur-3xl" />
        <div className="absolute left-[-48px] top-24 h-36 w-36 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-56px] top-44 h-44 w-44 rounded-full bg-sky-200/35 blur-3xl" />
      </div>

      <header className="relative z-10 flex h-14 items-center border-b border-white/35 bg-white/70 px-4 backdrop-blur-xl shadow-[0_8px_24px_rgba(15,23,42,0.06)]">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <h1 className="text-[15px] font-extrabold text-gray-900">
          {isEditMode ? '클린업 수정하기' : isOfficial ? '거북이 클린업 만들기' : '클린업 만들기'}
        </h1>
      </header>

      <div className="relative z-10 flex-1 overflow-y-auto px-4 py-5 pb-28 space-y-3">

        {/* 안내 배너 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={0}
          className="flex items-center gap-2 rounded-2xl border border-white/45 bg-white/60 px-4 py-3 backdrop-blur-lg shadow-sm"
        >
          <TurtleIcon size={16} />
          <span className="text-[11px] font-bold text-turtle-eye">로그인된 사용자만 클린업을 만들 수 있어요</span>
        </motion.div>

        {/* 섹션 1 — 기본 정보 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={1}
          className="rounded-2xl border border-white/45 bg-white/60 p-4 backdrop-blur-md shadow-sm"
        >
          <p className="mb-3 text-[11px] font-extrabold uppercase tracking-wider text-primary-500">기본 정보</p>
          <label htmlFor="raid-title" className="text-[12px] font-bold text-gray-700 mb-1.5 block">
            클린업 이름 <span className="text-red-400">*</span>
          </label>
          <input
            id="raid-title"
            name="title"
            type="text"
            value={resolvedTitle}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="예: 충장로 봄맞이 클린데이"
            className="w-full rounded-xl border border-gray-100 bg-white px-3.5 py-3 text-[13px] font-semibold text-gray-900 outline-none transition-colors focus:border-primary-400"
          />
        </motion.div>

        {/* 섹션 2 — 일정 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={2}
          className="rounded-2xl border border-white/45 bg-white/60 p-4 backdrop-blur-md shadow-sm"
        >
          <p className="mb-3 text-[11px] font-extrabold uppercase tracking-wider text-primary-500">일정</p>
          <div className="flex gap-2">
            <div className="min-w-0 flex-1">
              <label htmlFor="raid-start-at" className="text-[11px] font-bold text-gray-700 mb-1 block">시작</label>
              <input
                id="raid-start-at"
                name="startAt"
                type="datetime-local"
                value={resolvedStartAt}
                onChange={(e) => setStartAt(e.target.value)}
                className="w-full min-w-0 rounded-xl border border-gray-100 bg-white px-2 py-2.5 text-[11px] font-semibold text-gray-900 outline-none transition-colors focus:border-primary-400"
              />
            </div>
            <div className="min-w-0 flex-1">
              <label htmlFor="raid-end-at" className="text-[11px] font-bold text-gray-700 mb-1 block">종료</label>
              <input
                id="raid-end-at"
                name="endAt"
                type="datetime-local"
                value={resolvedEndAt}
                onChange={(e) => setEndAt(e.target.value)}
                className="w-full min-w-0 rounded-xl border border-gray-100 bg-white px-2 py-2.5 text-[11px] font-semibold text-gray-900 outline-none transition-colors focus:border-primary-400"
              />
            </div>
          </div>
        </motion.div>

        {/* 섹션 3 — 장소 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={3}
          className="relative z-10 rounded-2xl border border-white/45 bg-white/60 p-4 backdrop-blur-md shadow-sm"
        >
          <p className="mb-3 text-[11px] font-extrabold uppercase tracking-wider text-primary-500">장소</p>
          <label htmlFor="location-search" className="text-[12px] font-bold text-gray-700 mb-1.5 block">
            클린업 장소 <span className="text-red-400">*</span>
          </label>
          <LocationSearch selected={resolvedSelectedPlace ?? null} onSelect={setSelectedPlace} />
        </motion.div>

        {/* 섹션 4 — 참여 인원 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={4}
          className="rounded-2xl border border-white/45 bg-white/60 p-4 backdrop-blur-md shadow-sm"
        >
          <p className="mb-3 text-[11px] font-extrabold uppercase tracking-wider text-primary-500">참여 인원</p>
          <div className="flex items-center gap-3 mb-3">
            <button
              type="button"
              onClick={() => setTarget(Math.max(5, resolvedTarget - 5))}
              className="flex h-9 w-9 items-center justify-center rounded-full border border-gray-200 bg-white text-[18px] font-bold text-gray-500"
            >
              -
            </button>
            <div className="flex-1 text-center">
              <span className="text-[26px] font-extrabold text-gray-900">{resolvedTarget}</span>
              <span className="text-[13px] font-semibold text-gray-400 ml-1">명</span>
            </div>
            <button
              type="button"
              onClick={() => setTarget(Math.min(200, resolvedTarget + 5))}
              className="flex h-9 w-9 items-center justify-center rounded-full border border-emerald-200 bg-emerald-50 text-[18px] font-bold text-primary-600"
            >
              +
            </button>
          </div>
          <input
            id="raid-target"
            name="capacity"
            type="range"
            min={5}
            max={200}
            step={5}
            value={resolvedTarget}
            onChange={(e) => setTarget(Number(e.target.value))}
            className="w-full accent-primary-500"
          />
          <div className="flex justify-between mt-1">
            <span className="text-[10px] text-gray-300 font-semibold">5명</span>
            <span className="text-[10px] text-gray-300 font-semibold">200명</span>
          </div>
        </motion.div>

        {/* 섹션 5 — 소개 */}
        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={5}
          className="rounded-2xl border border-white/45 bg-white/60 p-4 backdrop-blur-md shadow-sm"
        >
          <p className="mb-3 text-[11px] font-extrabold uppercase tracking-wider text-primary-500">소개</p>
          <label htmlFor="raid-description" className="text-[12px] font-bold text-gray-700 mb-1.5 block">
            클린업 소개 <span className="text-red-400">*</span>
          </label>
          <textarea
            id="raid-description"
            name="description"
            value={resolvedDescription}
            onChange={(e) => setDescription(e.target.value.slice(0, 200))}
            placeholder="클린업에 대해 소개해 주세요.&#10;어떤 장소에서, 어떤 활동을 하는지 알려주세요!"
            rows={4}
            className="w-full resize-none rounded-xl border border-gray-100 bg-white px-3.5 py-3 text-[13px] font-semibold leading-relaxed text-gray-900 outline-none transition-colors focus:border-primary-400"
          />
          <p className="text-[10px] font-semibold text-gray-300 text-right mt-1">{resolvedDescription.length} / 200자</p>
        </motion.div>

        {/* 제출 버튼 */}
        <motion.button
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={6}
          whileTap={isValid ? { scale: 0.97 } : {}}
          onClick={handleSubmit}
          disabled={!isValid || createMutation.isPending}
          className={`w-full py-4 rounded-2xl text-[15px] font-extrabold transition-all ${
            isValid
              ? 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
              : 'bg-gray-100 text-gray-300 cursor-not-allowed'
          }`}
        >
          {createMutation.isPending ? (isEditMode ? '수정 중...' : '생성 중...') : isEditMode ? '클린업 수정하기 🐢' : isOfficial ? '거북이 클린업 만들기 🐢' : '클린업 만들기 🐢'}
        </motion.button>
      </div>

      <AnimatePresence>
        {showDateError && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 bg-black/40 z-50"
              onClick={() => setShowDateError(false)}
            />
            <div className="fixed inset-0 z-50 flex items-center justify-center px-5">
              <motion.div
                initial={{ opacity: 0, scale: 0.9, y: 20 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                exit={{ opacity: 0, scale: 0.9, y: 20 }}
                className="w-full max-w-[320px] rounded-2xl bg-white p-6 text-center shadow-float"
              >
                <div className="text-4xl mb-3">⏰</div>
                <h3 className="text-[17px] font-extrabold text-gray-900 mb-2">일정을 확인해 주세요</h3>
                <p className="text-[13px] font-medium text-gray-400 mb-5 leading-relaxed">
                  현재 시점보다 과거 일정으로는<br />클린업 생성이 불가합니다
                </p>
                <motion.button
                  whileTap={{ scale: 0.97 }}
                  onClick={() => setShowDateError(false)}
                  className="w-full py-3.5 rounded-xl bg-primary-500 text-white text-[14px] font-bold"
                >
                  확인
                </motion.button>
              </motion.div>
            </div>
          </>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {showSuccess && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 bg-black/40 z-50"
            />
            <div className="fixed inset-0 z-50 flex items-center justify-center px-5">
            <motion.div
              initial={{ opacity: 0, scale: 0.9, y: 20 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.9, y: 20 }}
              className="w-full max-w-[320px] rounded-2xl bg-white p-6 text-center shadow-float"
            >
              <motion.div
                animate={{ y: [0, -8, 0] }}
                transition={{ duration: 1.5, repeat: Infinity, ease: 'easeInOut' }}
                className="text-5xl mb-3"
              >
                🎉
              </motion.div>
              <h3 className="text-[18px] font-extrabold text-gray-900 mb-2">클린업이 생성됐어요!</h3>
              <p className="text-[13px] font-medium text-gray-400 mb-5">참여자들이 신청할 수 있어요</p>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => navigate(ROUTES.RAID, { replace: true })}
                className="w-full py-3.5 rounded-xl bg-primary-500 text-white text-[14px] font-bold"
              >
                확인
              </motion.button>
            </motion.div>
            </div>
          </>
        )}
      </AnimatePresence>

    </div>
  )
}
