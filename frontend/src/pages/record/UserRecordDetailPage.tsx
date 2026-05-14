import { useEffect, useRef, useState, type ReactNode } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { CalendarDays, Camera, Check, ChevronLeft, ChevronRight, MapPin, MessageCircle, Plus, Users, X } from 'lucide-react'
import { recordApi } from '@/api/record'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import TurtleIcon from '@/components/common/TurtleIcon'
import ChatSheet from '@/components/modals/ChatSheet'
import UploadSheet from '@/components/modals/UploadSheet'
import { ApiError } from '@/types/error'
import type { ChatPhotoResponse, CitizenRecordDetail, CitizenRecordParticipant, Raid } from '@/types'
import { isRaidChatClosed } from '@/utils/raidTiming'
import backgroundPng from '@/assets/background.png'

const fadeUp = {
  hidden: { opacity: 0, y: 18 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.07, duration: 0.42, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

function formatDate(d: string) {
  return new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })
}

function PhotoUnavailable() {
  return (
    <div className="flex h-full w-full flex-col items-center justify-center bg-slate-100 px-2 text-center">
      <Camera size={20} className="text-slate-300" />
      <span className="mt-1 text-[10px] font-black text-slate-400">사진을 볼 수 없어요</span>
    </div>
  )
}

function SummaryTile({
  icon,
  value,
  label,
}: {
  icon: ReactNode
  value: string
  label: string
}) {
  return (
    <div className="flex h-[100px] flex-col items-center justify-center rounded-[18px] bg-sky-50 px-2 text-center">
      <div className="flex h-7 items-center justify-center text-ocean-700">{icon}</div>
      <p className="mt-1 flex h-8 max-w-full items-center justify-center text-center text-[13px] font-black leading-tight text-ocean-700">
        <span className="max-w-full truncate whitespace-nowrap">{value}</span>
      </p>
      <p className="text-[11px] font-black text-slate-400">{label}</p>
    </div>
  )
}

function UploaderAvatar({ photo }: { photo: ChatPhotoResponse }) {
  if (photo.uploaderProfileImageUrl) {
    return (
      <img
        src={photo.uploaderProfileImageUrl}
        alt=""
        className="h-8 w-8 rounded-full object-cover"
      />
    )
  }

  return (
    <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white/18 text-white">
      <TurtleIcon size={18} />
    </span>
  )
}

export default function UserRecordDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const currentUserId = useAuthStore((s) => s.user?.id ?? s.user?.userId ?? null)
  const [showUpload, setShowUpload] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [uploadDoneToast, setUploadDoneToast] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState<ChatPhotoResponse | null>(null)
  const [photoSrcMap, setPhotoSrcMap] = useState<Record<string, string>>({})
  const [selectedPhotoIndex, setSelectedPhotoIndex] = useState<number | null>(null)
  const [touchStartX, setTouchStartX] = useState<number | null>(null)
  const objectUrlsRef = useRef<Set<string>>(new Set())
  const backTo = (location.state as { from?: string } | null)?.from ?? `${ROUTES.RECORD_LIST}?tab=user`

  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'auto' })
    document.querySelector('main')?.scrollTo({ top: 0, behavior: 'auto' })
    scrollRef.current?.scrollTo({ top: 0, behavior: 'auto' })
  }, [id])

  const { data: raid } = useQuery<CitizenRecordDetail>({
    queryKey: ['record', 'citizen', id],
    queryFn: () => recordApi.getCitizenRecordDetail(id!).then((r) => r.data),
    enabled: !!id,
  })

  const { data: photosData, error: photosError } = useQuery<{ photos: ChatPhotoResponse[] }>({
    queryKey: ['record', 'citizen', id, 'photos'],
    queryFn: () => recordApi.getRaidPhotos(id!).then((r) => ({ photos: r.data.photos })),
    enabled: !!id,
    retry: false,
  })

  const deletePhotoMutation = useMutation({
    mutationFn: (photoId: string) => recordApi.deleteRaidPhoto(id!, photoId),
    onSuccess: async () => {
      setDeleteTarget(null)
      setSelectedPhotoIndex(null)
      setTouchStartX(null)
      await queryClient.invalidateQueries({ queryKey: ['record', 'citizen', id, 'photos'] })
    },
  })

  useEffect(() => {
    if (!photosData?.photos.length) {
      setPhotoSrcMap({})
      setSelectedPhotoIndex(null)
      return
    }

    let disposed = false

    void Promise.all(
      photosData.photos.map(async (photo) => {
        try {
          const res = await recordApi.getPhotoBlob(photo.imageUrl)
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
  }, [photosData?.photos])

  useEffect(() => {
    return () => {
      objectUrlsRef.current.forEach((url) => URL.revokeObjectURL(url))
      objectUrlsRef.current.clear()
    }
  }, [])

  if (!raid) {
    return (
      <div className="flex min-h-full flex-col animate-pulse bg-slate-50">
        <div className="h-16 bg-white/70" />
        <div className="mx-4 mt-4 h-40 rounded-[28px] bg-slate-200" />
        <div className="space-y-3 px-4 py-4">
          <div className="h-32 rounded-2xl bg-white" />
          <div className="h-24 rounded-2xl bg-white" />
        </div>
      </div>
    )
  }

  const photos = photosData?.photos ?? []
  const visiblePhotos = photos.slice(0, 6)
  const hiddenPhotoCount = Math.max(photos.length - visiblePhotos.length, 0)
  const participants: CitizenRecordParticipant[] = raid.participants ?? []
  const isHost = !!currentUserId && currentUserId === raid.hostUserId
  const isParticipant = participants.some((member) => member.userId === currentUserId)
  const canUpload = isHost || isParticipant
  const hasRestrictedPhotoAccessError = photosError instanceof ApiError && photosError.code === 'CHAT_009'
  const selectedPhoto =
    selectedPhotoIndex !== null && selectedPhotoIndex >= 0 && selectedPhotoIndex < photos.length
      ? photos[selectedPhotoIndex]
      : null
  const chatRaid: Raid = {
    raidId: raid.raidId,
    raidType: raid.raidType,
    title: raid.title,
    description: raid.description,
    location: raid.location,
    lat: raid.lat,
    lng: raid.lng,
    status: raid.status,
    scheduledAt: raid.scheduledAt,
    startedAt: null,
    endsAt: raid.endsAt,
    targetCount: 0,
    participantCount: raid.participantCount,
    collectedCount: 0,
    uncollectedCount: 0,
    expired: raid.expired,
    hostUserId: raid.hostUserId,
    hostNickname: raid.hostNickname,
  }
  const canOpenChat = !isRaidChatClosed(chatRaid)

  const openPhotoViewer = (photoIndex: number) => {
    setSelectedPhotoIndex(photoIndex)
  }

  const closePhotoViewer = () => {
    setSelectedPhotoIndex(null)
    setTouchStartX(null)
  }

  const moveSelectedPhoto = (direction: 'prev' | 'next') => {
    if (!photos.length || selectedPhotoIndex === null) return

    const delta = direction === 'next' ? 1 : -1
    setSelectedPhotoIndex((currentIndex) => {
      if (currentIndex === null) return currentIndex
      return (currentIndex + delta + photos.length) % photos.length
    })
  }

  const handlePhotoTouchStart = (clientX: number) => {
    setTouchStartX(clientX)
  }

  const handlePhotoTouchEnd = (clientX: number) => {
    if (touchStartX === null) return

    const diffX = clientX - touchStartX
    setTouchStartX(null)

    if (Math.abs(diffX) < 40) return
    moveSelectedPhoto(diffX < 0 ? 'next' : 'prev')
  }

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
        <div className="absolute left-[-56px] top-36 h-44 w-44 rounded-full bg-emerald-200/35 blur-3xl" />
        <div className="absolute right-[-64px] top-56 h-48 w-48 rounded-full bg-sky-200/35 blur-3xl" />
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
          <p className="truncate text-[16px] font-black tracking-[-0.03em] text-slate-900">{raid.title}</p>
          <p className="mt-0.5 text-[11px] font-bold text-slate-400">에코 플로깅 기록</p>
        </div>
      </header>

      <div ref={scrollRef} className="relative z-10 flex-1 overflow-y-auto pb-24">
        {canOpenChat && (
          <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={0} className="px-4 pb-3">
            <button
              type="button"
              onClick={() => setShowChat(true)}
              className="flex w-full items-center justify-between rounded-[22px] border border-primary-100/80 bg-white/68 px-4 py-3 text-left shadow-[0_14px_34px_rgba(15,118,110,0.08)] backdrop-blur-xl"
            >
              <div>
                <p className="text-[14px] font-black text-primary-800">종료 후에도 채팅할 수 있어요</p>
                <p className="mt-1 text-[12px] font-semibold text-primary-600">
                  플로깅 종료 후 6시간 동안 대화를 이어갈 수 있어요.
                </p>
              </div>
              <span className="flex h-10 w-10 items-center justify-center rounded-full bg-ocean-600 text-white">
                <MessageCircle size={18} />
              </span>
            </button>
          </motion.div>
        )}

        <motion.section variants={fadeUp} initial="hidden" animate="visible" custom={1} className="px-4">
          <div className="rounded-[30px] border border-white/60 bg-white/58 p-5 shadow-[0_22px_54px_rgba(15,118,110,0.12)] backdrop-blur-xl">
            <div className="flex items-start justify-between gap-4">
              <div className="min-w-0 flex-1">
                <h1 className="text-[25px] font-black leading-[1.12] tracking-[-0.05em] text-slate-900">{raid.title}</h1>
                <p className="mt-2 text-[12px] font-bold text-slate-500">by {raid.hostNickname ?? '알 수 없음'}</p>
              </div>
              {canUpload && (
                <span className="flex items-center gap-1 rounded-full bg-ocean-600 px-3 py-1.5 text-[10px] font-black text-white shadow-[0_8px_18px_rgba(14,116,144,0.18)]">
                  <Check size={11} strokeWidth={3} />
                  참여 완료
                </span>
              )}
            </div>
            <div className="mt-4 grid grid-cols-3 gap-2.5">
              <SummaryTile icon={<Users size={21} strokeWidth={2.6} />} value={`${raid.participantCount}명`} label="참여자" />
              <SummaryTile icon={<CalendarDays size={21} strokeWidth={2.6} />} value={formatDate(raid.scheduledAt)} label="일시" />
              <SummaryTile icon={<MapPin size={21} strokeWidth={2.6} />} value={raid.location} label="장소" />
            </div>
          </div>
        </motion.section>

        {raid.description && (
          <motion.section
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="mx-4 mt-3 rounded-[24px] border border-white/60 bg-white/62 p-5 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl"
          >
            <h3 className="mb-3 text-[15px] font-black text-slate-900">플로깅 소개</h3>
            <p className="rounded-2xl bg-slate-50/90 p-4 text-[13px] font-semibold leading-[1.8] text-slate-500">
              {raid.description}
            </p>
          </motion.section>
        )}

        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="mx-4 mt-3 rounded-[28px] border border-white/60 bg-white/62 p-4 shadow-[0_18px_42px_rgba(15,23,42,0.07)] backdrop-blur-xl"
        >
          <div className="mb-3 flex items-center justify-between">
            <div>
              <h3 className="text-[17px] font-black tracking-[-0.03em] text-slate-900">플로깅 사진</h3>
              <p className="mt-1 text-[11px] font-bold text-slate-400">{photos.length}장의 기록</p>
            </div>
            {canUpload && (
              <button
                onClick={() => setShowUpload(true)}
                className="flex items-center gap-1 rounded-full bg-primary-600 px-3.5 py-2 text-[11px] font-black text-white shadow-[0_8px_18px_rgba(5,150,105,0.2)] transition-transform active:scale-95"
                type="button"
              >
                <Plus size={13} strokeWidth={3} />
                사진 추가
              </button>
            )}
          </div>
          <div className="grid grid-cols-3 gap-2">
            {visiblePhotos.map((photo, index) => {
              const isMoreTile = hiddenPhotoCount > 0 && index === visiblePhotos.length - 1
              const photoKey = photo.photoId || `${photo.imageUrl}-${index}`
              return (
              <button
                key={photoKey}
                type="button"
                onClick={() => openPhotoViewer(index)}
                className={`relative overflow-hidden rounded-[18px] bg-slate-100 transition-transform active:scale-[0.98] ${
                  index === 0 ? 'col-span-2 row-span-2 aspect-square' : 'aspect-square'
                }`}
              >
                {photoSrcMap[photo.photoId] ? (
                  <img
                    src={photoSrcMap[photo.photoId]}
                    alt=""
                    className="h-full w-full object-cover"
                    loading="lazy"
                  />
                ) : (
                  <PhotoUnavailable />
                )}
                {photo.visibility === 'PARTICIPANTS_ONLY' && (
                  <div className="absolute right-2 top-2 rounded-full bg-ocean-700/75 px-2 py-1 text-[9px] font-black text-white backdrop-blur-sm">
                    참여자 공개
                  </div>
                )}
                {isMoreTile && (
                  <div className="absolute inset-0 z-10 flex items-center justify-center bg-cyan-950/55 backdrop-blur-[3px]">
                    <span className="rounded-full bg-white/18 px-4 py-2 text-[24px] font-black tracking-[-0.04em] text-white shadow-[0_8px_20px_rgba(8,47,73,0.24)]">
                      +{hiddenPhotoCount}
                    </span>
                  </div>
                )}
              </button>
              )
            })}
            {photos.length === 0 && !canUpload && (
              <div className="col-span-3 flex flex-col items-center justify-center rounded-[22px] bg-slate-50 px-4 py-12 text-center">
                <Camera size={28} className="text-slate-300" />
                <p className="mt-3 text-[13px] font-black text-slate-500">아직 사진이 없어요</p>
                <p className="mt-1 text-[11px] font-bold text-slate-400">참여자가 올린 사진이 이곳에 모여요</p>
              </div>
            )}
          </div>
          {hasRestrictedPhotoAccessError && (
            <p className="mt-3 rounded-2xl bg-amber-50 px-4 py-3 text-[12px] font-bold text-amber-700">
              참여자 전용 사진이 포함되어 있어 현재 계정으로는 사진 목록을 볼 수 없어요.
            </p>
          )}
        </motion.section>

        <motion.section
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={4}
          className="mx-4 mt-3 rounded-[24px] border border-white/60 bg-white/62 p-5 shadow-[0_14px_34px_rgba(15,23,42,0.06)] backdrop-blur-xl"
        >
          <h3 className="mb-3 text-[15px] font-black text-slate-900">참여자</h3>
          <div className="flex flex-wrap gap-2">
            {participants.map((member, index) => (
              <div
                key={member.participationId || `${member.userId}-${index}`}
                className={`flex items-center gap-1.5 rounded-full px-3 py-2 text-[12px] font-black ${
                  member.userId === raid.hostUserId
                    ? 'border border-primary-200 bg-primary-50 text-primary-700'
                    : 'border border-white/70 bg-white/70 text-slate-600'
                }`}
              >
                <TurtleIcon size={16} />
                {member.user.nickname}
                {member.userId === raid.hostUserId && (
                  <span className="rounded-full bg-primary-600 px-1.5 py-0.5 text-[9px] text-white">주최</span>
                )}
              </div>
            ))}
          </div>
        </motion.section>
      </div>

      <UploadSheet
        open={showUpload}
        raidId={id!}
        allowParticipantOnly={canUpload}
        showVisibilitySettings
        onClose={() => setShowUpload(false)}
        onSuccess={() => {
          setShowUpload(false)
          setUploadDoneToast(true)
          setTimeout(() => setUploadDoneToast(false), 3000)
        }}
      />

      <ChatSheet open={showChat} raid={chatRaid} onClose={() => setShowChat(false)} />

      <AnimatePresence>
        {selectedPhoto && (
          <motion.div
            key={`photo-viewer-${selectedPhoto.photoId || selectedPhotoIndex}`}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-[80] bg-black/90 backdrop-blur-sm"
            onClick={closePhotoViewer}
          >
            <div className="absolute inset-x-0 top-0 flex items-center justify-between gap-3 px-4 pb-3 pt-4">
              <div className="flex min-w-0 items-center gap-2">
                <div className="flex min-w-0 items-center gap-2 rounded-full bg-white/12 py-1 pl-1 pr-3 text-white backdrop-blur">
                  <UploaderAvatar photo={selectedPhoto} />
                  <span className="max-w-[112px] truncate text-[12px] font-bold">
                    {selectedPhoto.uploaderNickname}
                  </span>
                </div>
                <div className="rounded-full bg-white/12 px-3 py-1.5 text-[12px] font-semibold text-white">
                  {selectedPhotoIndex! + 1} / {photos.length}
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-2">
                {selectedPhoto.canDelete && (
                  <button
                    type="button"
                    onClick={(event) => {
                      event.stopPropagation()
                      deletePhotoMutation.reset()
                      setDeleteTarget(selectedPhoto)
                    }}
                    className="rounded-full bg-red-500/88 px-3 py-2 text-[12px] font-black text-white shadow-[0_8px_18px_rgba(239,68,68,0.2)]"
                  >
                    삭제
                  </button>
                )}
                <button
                  type="button"
                  onClick={closePhotoViewer}
                  className="flex h-10 w-10 items-center justify-center rounded-full bg-white/12 text-white"
                  aria-label="사진 닫기"
                >
                  <X size={20} />
                </button>
              </div>
            </div>

            <div
              className="flex h-full items-center justify-center px-4 pb-8 pt-20"
              onClick={(event) => event.stopPropagation()}
              onTouchStart={(event) => handlePhotoTouchStart(event.changedTouches[0].clientX)}
              onTouchEnd={(event) => handlePhotoTouchEnd(event.changedTouches[0].clientX)}
            >
              {photos.length > 1 && (
                <button
                  type="button"
                  onClick={() => moveSelectedPhoto('prev')}
                  className="absolute left-3 top-1/2 z-10 flex h-11 w-11 -translate-y-1/2 items-center justify-center rounded-full bg-white/12 text-white backdrop-blur active:scale-95"
                  aria-label="이전 사진"
                >
                  <ChevronLeft size={22} />
                </button>
              )}

              {photoSrcMap[selectedPhoto.photoId] ? (
                <motion.img
                  key={selectedPhoto.photoId || `${selectedPhoto.imageUrl}-${selectedPhotoIndex}`}
                  initial={{ opacity: 0, scale: 0.96 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.96 }}
                  transition={{ duration: 0.2, ease: 'easeOut' }}
                  src={photoSrcMap[selectedPhoto.photoId]}
                  alt=""
                  className="max-h-full w-full max-w-5xl rounded-2xl object-contain"
                />
              ) : (
                <div className="flex h-[260px] w-full max-w-sm items-center justify-center rounded-2xl bg-white/10">
                  <PhotoUnavailable />
                </div>
              )}

              {photos.length > 1 && (
                <button
                  type="button"
                  onClick={() => moveSelectedPhoto('next')}
                  className="absolute right-3 top-1/2 z-10 flex h-11 w-11 -translate-y-1/2 items-center justify-center rounded-full bg-white/12 text-white backdrop-blur active:scale-95"
                  aria-label="다음 사진"
                >
                  <ChevronRight size={22} />
                </button>
              )}
            </div>

            <div className="absolute inset-x-0 bottom-0 flex items-center justify-center px-4 pb-6">
              <div className="rounded-full bg-white/12 px-3 py-1.5 text-[12px] font-medium text-white">
                {selectedPhoto.visibility === 'PARTICIPANTS_ONLY' ? '참여자만 공개' : '전체 공개'}
              </div>
            </div>
          </motion.div>
        )}

        {deleteTarget && (
          <motion.div
            key={`delete-photo-${deleteTarget.photoId || 'unknown'}`}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-[90] flex items-center justify-center bg-slate-950/55 px-5 backdrop-blur-sm"
            onClick={() => {
              if (!deletePhotoMutation.isPending) {
                deletePhotoMutation.reset()
                setDeleteTarget(null)
              }
            }}
          >
            <motion.div
              initial={{ opacity: 0, y: 18, scale: 0.96 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 18, scale: 0.96 }}
              transition={{ duration: 0.18, ease: 'easeOut' }}
              className="w-full max-w-[320px] rounded-[28px] bg-white p-5 text-center shadow-[0_24px_70px_rgba(15,23,42,0.24)]"
              onClick={(event) => event.stopPropagation()}
            >
              <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-red-50 text-red-500">
                <X size={22} />
              </div>
              <h3 className="text-[18px] font-black tracking-[-0.03em] text-slate-900">사진을 삭제하시겠습니까?</h3>
              <p className="mt-2 text-[12px] font-semibold leading-relaxed text-slate-500">
                삭제한 사진은 기록에서 바로 사라집니다.
              </p>
              {deletePhotoMutation.isError && (
                <p className="mt-3 text-[12px] font-bold text-red-500">사진 삭제에 실패했어요. 다시 시도해주세요.</p>
              )}
              <div className="mt-5 grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={() => {
                    deletePhotoMutation.reset()
                    setDeleteTarget(null)
                  }}
                  disabled={deletePhotoMutation.isPending}
                  className="rounded-2xl bg-slate-100 py-3 text-[13px] font-black text-slate-500 disabled:opacity-60"
                >
                  취소
                </button>
                <button
                  type="button"
                  onClick={() => deletePhotoMutation.mutate(deleteTarget.photoId)}
                  disabled={deletePhotoMutation.isPending}
                  className="rounded-2xl bg-red-500 py-3 text-[13px] font-black text-white shadow-[0_10px_24px_rgba(239,68,68,0.22)] disabled:opacity-60"
                >
                  {deletePhotoMutation.isPending ? '삭제 중...' : '삭제하기'}
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}

        {uploadDoneToast && (
          <motion.div
            key="photo-upload-toast"
            initial={{ opacity: 0, y: 20, x: '-50%' }}
            animate={{ opacity: 1, y: 0, x: '-50%' }}
            exit={{ opacity: 0, y: 20, x: '-50%' }}
            transition={{ type: 'spring', stiffness: 400, damping: 28 }}
            className="fixed bottom-8 left-1/2 z-50 flex items-center gap-2 whitespace-nowrap rounded-full bg-primary-700 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Check size={15} className="text-primary-400" />
            사진 업로드 완료!
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
