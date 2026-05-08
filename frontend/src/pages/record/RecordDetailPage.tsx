import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { ChevronLeft, ImageOff, MapPin, X } from 'lucide-react'
import { recordApi } from '@/api/record'
import { isKakaoKeySet, loadKakaoBasicMap } from '@/utils/kakaoMap'
import type { OfficialRecordDetail, RecordTrashPhotoCursorResponse } from '@/types'
import backgroundPng from '@/assets/background.png'

type TrashItem = OfficialRecordDetail['collectionByType'][number]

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

  useEffect(() => {
    if (!isKakaoKeySet()) {
      setFailed(true)
      return
    }

    let disposed = false

    loadKakaoBasicMap()
      .then(() => {
        if (disposed || !containerRef.current) return
        const center = new window.kakao.maps.LatLng(record.location.lat, record.location.lng)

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
  }, [record.location.lat, record.location.lng])

  return (
    <div className="relative overflow-hidden rounded-[26px] border border-white/55 bg-white/55 shadow-[0_20px_46px_rgba(15,118,110,0.12)]">
      <div ref={containerRef} className="h-[230px] w-full bg-slate-100" />
      {failed && (
        <div className="absolute inset-0 flex flex-col items-center justify-center bg-slate-100 text-center">
          <MapPin size={26} className="text-emerald-600" />
          <p className="mt-2 text-[12px] font-bold text-slate-500">지도를 불러오지 못했어요</p>
        </div>
      )}
      <div className="absolute bottom-3 left-3 right-3 rounded-[20px] border border-white/55 bg-white/82 px-4 py-3 shadow-[0_12px_28px_rgba(15,23,42,0.08)] backdrop-blur-xl">
        <p className="flex min-w-0 items-center gap-2 text-[13px] font-black text-slate-800">
          <MapPin size={16} className="shrink-0 text-emerald-600" />
          <span className="truncate">{record.location.name}</span>
        </p>
      </div>
    </div>
  )
}

function TrashBubble({
  item,
  size,
  index,
  onClick,
}: {
  item: TrashItem
  size: number
  index: number
  onClick: () => void
}) {
  const tone = TRASH_TONES[item.type] ?? TRASH_TONES.STYROFOAM
  const hasPhotos = item.photoCount > 0 && !!item.photosEndpoint

  return (
    <motion.button
      type="button"
      onClick={onClick}
      initial={{ opacity: 0, scale: 0.82, y: 20 }}
      animate={{ opacity: 1, scale: 1, y: 0 }}
      transition={{ delay: 0.25 + index * 0.05, duration: 0.42, ease: 'easeOut' }}
      className={`relative flex shrink-0 flex-col items-center justify-center rounded-full bg-gradient-to-br ${tone.bg} ${tone.text} ${tone.shadow} ring-4 ${tone.ring} transition-transform active:scale-95`}
      style={{ width: size, height: size }}
    >
      <span className="max-w-[78%] break-keep text-center text-[13px] font-black leading-tight">{item.label}</span>
      <span className="mt-1 text-[18px] font-black leading-none tracking-[-0.04em]">{item.count.toLocaleString()}건</span>
      <span className="mt-1 text-[10px] font-extrabold opacity-70">{hasPhotos ? `사진 ${item.photoCount}장` : '사진 없음'}</span>
    </motion.button>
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
        try {
          const res = await recordApi.getPhotoBlob(photo.thumbnailUrl || photo.imageUrl)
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
  }, [photos])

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
          <button type="button" aria-label="닫기" onClick={onClose} className="absolute inset-0 bg-slate-950/35 backdrop-blur-[2px]" />
          <motion.div
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={{ type: 'spring', stiffness: 320, damping: 32 }}
            className="absolute bottom-0 left-0 right-0 max-h-[78vh] overflow-hidden rounded-t-[34px] border border-white/60 bg-[#f4fbf8] shadow-[0_-20px_60px_rgba(15,23,42,0.2)]"
          >
            <div className="flex items-start justify-between gap-4 border-b border-white/70 px-5 pb-4 pt-5">
              <div>
                <p className="text-[12px] font-black text-red-500">수거 사진</p>
                <h2 className="mt-1 text-[22px] font-black tracking-[-0.05em] text-slate-950">
                  {selected.label} {selected.count.toLocaleString()}건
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
                  <p className="mt-3 text-[13px] font-bold text-slate-500">이 종류의 사진은 아직 없어요</p>
                </div>
              ) : photosQuery.isError ? (
                <div className="rounded-[24px] bg-white/70 px-4 py-10 text-center">
                  <p className="text-[13px] font-bold text-slate-500">사진을 볼 권한이 없거나 불러오지 못했어요</p>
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
                  <p className="mt-3 text-[13px] font-bold text-slate-500">이 종류의 사진은 아직 없어요</p>
                </div>
              ) : (
                <>
                  <div className="grid grid-cols-2 gap-3">
                    {photos.map((photo) => (
                      <div key={photo.photoId} className="aspect-square overflow-hidden rounded-[24px] bg-white/70 shadow-[0_12px_26px_rgba(15,23,42,0.07)]">
                        {photoSrcMap[photo.photoId] ? (
                          <img src={photoSrcMap[photo.photoId]} alt={`${selected.label} 수거 사진`} className="h-full w-full object-cover" />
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
                      {photosQuery.isFetchingNextPage ? '불러오는 중' : '사진 더 보기'}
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
  const [selectedTrash, setSelectedTrash] = useState<TrashItem | null>(null)

  const { data: record, isLoading } = useQuery<OfficialRecordDetail>({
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

  const formatDate = (d: string) =>
    new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })

  const sortedTrash = [...record.collectionByType].sort((a, b) => b.count - a.count)
  const maxCount = Math.max(...sortedTrash.map((item) => item.count), 1)
  const uncollected =
    record.summary.uncollected.status === 'AVAILABLE' && typeof record.summary.uncollected.count === 'number'
      ? record.summary.uncollected.count
      : '집계 전'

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
          onClick={() => navigate(-1)}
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

      <div className="relative z-10 flex-1 overflow-y-auto pb-24">
        <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={0} className="px-4">
          <div className="overflow-hidden rounded-[32px] border border-white/60 bg-white/54 p-4 shadow-[0_22px_54px_rgba(15,118,110,0.13)] backdrop-blur-xl">
            <div className="mb-4">
              <p className="text-[12px] font-black text-primary-700">터틀 플로깅 기록</p>
              <h1 className="mt-1 text-[25px] font-black leading-[1.12] tracking-[-0.055em] text-slate-950">{record.title}</h1>
            </div>
            <RecordLocationMap record={record} />
          </div>
        </motion.section>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={1} className="mt-4 grid grid-cols-3 gap-2.5 px-4">
          <MetricCard value={record.summary.collectedCount} label="수거건수" tone="text-primary-700" />
          <MetricCard value={record.summary.participantCount} label="참여자" tone="text-ocean-700" />
          <MetricCard value={uncollected} label="미수거" tone="text-red-500" />
        </motion.div>

        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={2}
          className="mx-4 mt-4 rounded-[30px] border border-white/60 bg-slate-900/90 p-5 shadow-[0_20px_54px_rgba(15,23,42,0.18)] backdrop-blur-xl"
        >
          <div className="mb-5">
            <p className="text-[12px] font-black text-red-300">수거 분포</p>
            <h2 className="mt-1 text-[23px] font-black tracking-[-0.055em] text-white">어떤 쓰레기가 가장 많았을까요</h2>
            <p className="mt-2 text-[12px] font-semibold leading-relaxed text-slate-300">
              원이 클수록 더 많이 발견된 쓰레기입니다. 각 원을 누르면 현장 사진을 볼 수 있어요.
            </p>
          </div>

          {sortedTrash.length === 0 ? (
            <div className="rounded-[24px] bg-white/10 px-4 py-10 text-center text-[13px] font-bold text-slate-300">
              아직 분류된 수거 기록이 없어요
            </div>
          ) : (
            <div className="flex min-h-[300px] flex-wrap items-center justify-center gap-4">
              {sortedTrash.map((item, index) => {
                const ratio = item.count / maxCount
                const size = Math.round(86 + ratio * 74)
                return (
                  <TrashBubble
                    key={item.type}
                    item={item}
                    index={index}
                    size={size}
                    onClick={() => setSelectedTrash(item)}
                  />
                )
              })}
            </div>
          )}
        </motion.section>

        {record.description && (
          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={3}
            className="mx-4 mt-4 rounded-[26px] border border-white/60 bg-white/62 p-5 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl"
          >
            <h3 className="mb-2 text-[15px] font-black text-slate-900">플로깅 소개</h3>
            <p className="whitespace-pre-line text-[13px] font-semibold leading-[1.8] text-slate-600">{record.description}</p>
          </motion.section>
        )}
      </div>

      <PhotoSheet record={record} selected={selectedTrash} onClose={() => setSelectedTrash(null)} />
    </div>
  )
}
