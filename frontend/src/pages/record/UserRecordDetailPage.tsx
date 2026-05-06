import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, ChevronRight, Plus, Check, X, MessageCircle } from 'lucide-react'
import { recordApi } from '@/api/record'
import { useAuthStore } from '@/stores/useAuthStore'
import TurtleIcon from '@/components/common/TurtleIcon'
import ChatSheet from '@/components/modals/ChatSheet'
import UploadSheet from '@/components/modals/UploadSheet'
import { ApiError } from '@/types/error'
import type { ChatPhotoResponse, CitizenRecordDetail, CitizenRecordParticipant, Raid } from '@/types'
import { isRaidChatClosed } from '@/utils/raidTiming'

const BANNER_GRADIENTS = [
  'linear-gradient(135deg, #0F6E56 0%, #1D9E75 50%, #5DCAA5 100%)',
  'linear-gradient(135deg, #0369a1 0%, #0ea5e9 50%, #7dd3fc 100%)',
  'linear-gradient(135deg, #7c3aed 0%, #a78bfa 50%, #c4b5fd 100%)',
  'linear-gradient(135deg, #b45309 0%, #f59e0b 50%, #fde68a 100%)',
]

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.5, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

function formatDate(d: string) {
  return new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })
}

export default function UserRecordDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const currentUserId = useAuthStore((s) => s.user?.id ?? s.user?.userId ?? null)
  const [showUpload, setShowUpload] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [uploadDoneToast, setUploadDoneToast] = useState(false)
  const [photoSrcMap, setPhotoSrcMap] = useState<Record<string, string>>({})
  const [selectedPhotoIndex, setSelectedPhotoIndex] = useState<number | null>(null)
  const [touchStartX, setTouchStartX] = useState<number | null>(null)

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

  useEffect(() => {
    if (!photosData?.photos.length) {
      setPhotoSrcMap({})
      setSelectedPhotoIndex(null)
      return
    }

    let disposed = false
    const objectUrls: string[] = []

    void Promise.all(
      photosData.photos.map(async (photo) => {
        try {
          const res = await recordApi.getPhotoBlob(photo.imageUrl)
          const objectUrl = URL.createObjectURL(res.data)
          objectUrls.push(objectUrl)
          return [photo.photoId, objectUrl] as const
        } catch {
          return [photo.photoId, photo.imageUrl] as const
        }
      }),
    ).then((entries) => {
      if (disposed) return
      setPhotoSrcMap(Object.fromEntries(entries))
    })

    return () => {
      disposed = true
      objectUrls.forEach((url) => URL.revokeObjectURL(url))
    }
  }, [photosData?.photos])

  if (!raid) {
    return (
      <div className="flex min-h-full flex-col animate-pulse bg-gray-50">
        <div className="h-14 border-b border-gray-100 bg-white" />
        <div className="h-[140px] bg-gray-200" />
        <div className="space-y-3 px-4 py-4">
          <div className="h-20 rounded-2xl bg-white" />
          <div className="h-32 rounded-2xl bg-white" />
        </div>
      </div>
    )
  }

  const photos = photosData?.photos ?? []
  const participants: CitizenRecordParticipant[] = raid.participants ?? []
  const isHost = !!currentUserId && currentUserId === raid.hostUserId
  const isParticipant = participants.some((member) => member.userId === currentUserId)
  const canUpload = isHost || isParticipant
  const hasRestrictedPhotoAccessError =
    photosError instanceof ApiError && photosError.code === 'CHAT_009'
  const bannerGradient =
    BANNER_GRADIENTS[raid.raidId.charCodeAt(raid.raidId.length - 1) % BANNER_GRADIENTS.length]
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
    <div className="flex min-h-full flex-col bg-gray-50">
      <header className="flex h-14 items-center border-b border-gray-100 bg-white px-4">
        <button onClick={() => navigate(-1)} className="mr-3" type="button">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <div className="min-w-0 flex-1">
          <p className="truncate text-[15px] font-extrabold text-gray-900">{raid.title}</p>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto pb-24">
        {canOpenChat && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={0}
            className="px-4 pt-4"
          >
            <button
              type="button"
              onClick={() => setShowChat(true)}
              className="flex w-full items-center justify-between rounded-2xl border border-emerald-100 bg-emerald-50 px-4 py-3 text-left shadow-card"
            >
              <div>
                <p className="text-[14px] font-extrabold text-emerald-700">종료 후에도 채팅할 수 있어요</p>
                <p className="mt-1 text-[12px] font-semibold text-emerald-600">
                  클린업 종료 후 6시간 동안 대화를 이어갈 수 있어요.
                </p>
              </div>
              <span className="flex h-10 w-10 items-center justify-center rounded-full bg-white text-emerald-600">
                <MessageCircle size={18} />
              </span>
            </button>
          </motion.div>
        )}

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={0}
          className="relative flex h-[140px] items-center justify-center overflow-hidden"
          style={{ background: bannerGradient }}
        >
          <motion.span
            className="text-[56px]"
            animate={{ y: [0, -5, 0], rotate: [0, 3, -3, 0] }}
            transition={{ duration: 4, repeat: Infinity, ease: 'easeInOut' }}
          >
            🌊
          </motion.span>
          <div className="absolute bottom-4 left-5 right-5">
            <p className="text-[16px] font-extrabold text-white drop-shadow-sm">{raid.title}</p>
            <p className="mt-0.5 text-[12px] font-semibold text-white/80">
              👤 by {raid.hostNickname ?? '알 수 없음'}
            </p>
          </div>
          <div className="absolute right-4 top-3 rounded-full bg-white/20 px-3 py-1 text-[10px] font-bold text-white backdrop-blur-sm">
            종료 ✓
          </div>
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="grid grid-cols-3 gap-2.5 px-4 py-4"
        >
          <div className="rounded-2xl bg-primary-50 py-4 text-center">
            <p className="text-[20px] font-extrabold text-primary-600">{raid.participantCount}명</p>
            <p className="mt-1 text-[10px] font-bold text-gray-400">참여자</p>
          </div>
          <div className="rounded-2xl border border-gray-100 bg-white py-4 text-center shadow-card">
            <p className="text-[13px] font-extrabold leading-tight text-gray-900">
              {formatDate(raid.scheduledAt)}
            </p>
            <p className="mt-1 text-[10px] font-bold text-gray-400">일시</p>
          </div>
          <div className="rounded-2xl border border-gray-100 bg-white px-2 py-4 text-center shadow-card">
            <p className="truncate text-[13px] font-extrabold leading-tight text-gray-900">
              {raid.location}
            </p>
            <p className="mt-1 text-[10px] font-bold text-gray-400">장소</p>
          </div>
        </motion.div>

        {raid.description && (
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="visible"
            custom={2}
            className="mx-4 mb-3 rounded-2xl border border-gray-100 bg-white p-5 shadow-card"
          >
            <h3 className="mb-3 text-[15px] font-extrabold text-gray-900">레이드 소개</h3>
            <p className="rounded-xl bg-gray-50 p-4 text-[13px] font-semibold leading-[1.8] text-gray-500">
              {raid.description}
            </p>
          </motion.div>
        )}

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="mx-4 mb-3 rounded-2xl border border-gray-100 bg-white p-5 shadow-card"
        >
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-[15px] font-extrabold text-gray-900">클린업 사진</h3>
            <div className="flex items-center gap-2">
              <span className="text-[11px] font-semibold text-gray-300">{photos.length}장</span>
              {canUpload && (
                <button
                  onClick={() => setShowUpload(true)}
                  className="flex items-center gap-1 rounded-lg bg-primary-500 px-2.5 py-1.5 text-[11px] font-bold text-white transition-transform active:scale-95"
                  type="button"
                >
                  <Plus size={12} /> 사진 올리기
                </button>
              )}
            </div>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {photos.map((photo, index) => (
              <button
                key={photo.photoId}
                type="button"
                onClick={() => openPhotoViewer(index)}
                className="relative aspect-square overflow-hidden rounded-xl bg-gray-100 transition-transform active:scale-[0.98]"
              >
                <img
                  src={photoSrcMap[photo.photoId] ?? photo.imageUrl}
                  alt=""
                  className="h-full w-full object-cover"
                  loading="lazy"
                />
                {photo.visibility === 'PARTICIPANTS_ONLY' && (
                  <div className="absolute right-1.5 top-1.5 rounded-md bg-black/50 px-1.5 py-0.5 text-[9px] font-bold text-white backdrop-blur-sm">
                    🔒
                  </div>
                )}
              </button>
            ))}
            {canUpload && (
              <button
                onClick={() => setShowUpload(true)}
                className="flex aspect-square flex-col items-center justify-center gap-1 rounded-xl border-2 border-dashed border-gray-200 text-gray-300 transition-colors active:bg-gray-50"
                type="button"
              >
                <Plus size={20} strokeWidth={1.5} />
                <span className="text-[10px] font-semibold">추가</span>
              </button>
            )}
            {photos.length === 0 && !canUpload && (
              <>
                {[
                  { emoji: '🌿', bg: 'bg-mint-50' },
                  { emoji: '🐢', bg: 'bg-ocean-50' },
                  { emoji: '♻️', bg: 'bg-amber-50' },
                ].map((item, index) => (
                  <div
                    key={index}
                    className={`flex aspect-square items-center justify-center rounded-xl text-2xl ${item.bg}`}
                  >
                    {item.emoji}
                  </div>
                ))}
              </>
            )}
          </div>
          {hasRestrictedPhotoAccessError && (
            <p className="mt-3 text-[12px] font-medium text-amber-600">
              참여자 전용 사진이 포함되어 있어 현재 계정으로는 사진 목록을 볼 수 없어요.
            </p>
          )}
        </motion.div>

        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={4}
          className="mx-4 rounded-2xl border border-gray-100 bg-white p-5 shadow-card"
        >
          <h3 className="mb-3 text-[15px] font-extrabold text-gray-900">참여자</h3>
          <div className="flex flex-wrap gap-2">
            {participants.map((member, index) => (
              <div
                key={member.participationId || `${member.userId}-${index}`}
                className={`flex items-center gap-1.5 rounded-xl px-3 py-2 text-[12px] font-bold ${
                  member.userId === raid.hostUserId
                    ? 'border border-primary-200 bg-primary-50 text-primary-700'
                    : 'border border-gray-100 bg-gray-50 text-gray-600'
                }`}
              >
                <TurtleIcon size={16} />
                {member.user.nickname}
                {member.userId === raid.hostUserId && (
                  <span className="rounded-full bg-primary-500 px-1.5 py-0.5 text-[9px] text-white">
                    주최
                  </span>
                )}
              </div>
            ))}
          </div>
        </motion.div>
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
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-[80] bg-black/90 backdrop-blur-sm"
            onClick={closePhotoViewer}
          >
            <div className="absolute inset-x-0 top-0 flex items-center justify-between px-4 pb-3 pt-4">
              <div className="rounded-full bg-white/12 px-3 py-1.5 text-[12px] font-semibold text-white">
                {selectedPhotoIndex! + 1} / {photos.length}
              </div>
              <button
                type="button"
                onClick={closePhotoViewer}
                className="flex h-10 w-10 items-center justify-center rounded-full bg-white/12 text-white"
                aria-label="사진 닫기"
              >
                <X size={20} />
              </button>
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

              <motion.img
                key={selectedPhoto.photoId}
                initial={{ opacity: 0, scale: 0.96 }}
                animate={{ opacity: 1, scale: 1 }}
                exit={{ opacity: 0, scale: 0.96 }}
                transition={{ duration: 0.2, ease: 'easeOut' }}
                src={photoSrcMap[selectedPhoto.photoId] ?? selectedPhoto.imageUrl}
                alt=""
                className="max-h-full w-full max-w-5xl rounded-2xl object-contain"
              />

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

        {uploadDoneToast && (
          <motion.div
            initial={{ opacity: 0, y: 20, x: '-50%' }}
            animate={{ opacity: 1, y: 0, x: '-50%' }}
            exit={{ opacity: 0, y: 20, x: '-50%' }}
            transition={{ type: 'spring', stiffness: 400, damping: 28 }}
            className="fixed bottom-8 left-1/2 z-50 flex items-center gap-2 whitespace-nowrap rounded-full bg-gray-900 px-5 py-3 text-[13px] font-semibold text-white shadow-float"
          >
            <Check size={15} className="text-primary-400" />
            사진이 올라갔어요!
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
