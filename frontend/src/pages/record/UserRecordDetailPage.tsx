import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, Plus, Check } from 'lucide-react'
import { raidApi, type ChatPhotoResponse } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import TurtleIcon from '@/components/common/TurtleIcon'
import UploadSheet from '@/components/modals/UploadSheet'
import type { Raid } from '@/types'

const BANNER_GRADIENTS = [
  'linear-gradient(135deg, #0F6E56 0%, #1D9E75 50%, #5DCAA5 100%)',
  'linear-gradient(135deg, #0369a1 0%, #0ea5e9 50%, #7dd3fc 100%)',
  'linear-gradient(135deg, #7c3aed 0%, #a78bfa 50%, #c4b5fd 100%)',
  'linear-gradient(135deg, #b45309 0%, #f59e0b 50%, #fde68a 100%)',
]

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1, y: 0,
    transition: { delay: i * 0.08, duration: 0.5, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

function formatDate(d: string) {
  return new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })
}

export default function UserRecordDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const [showUpload, setShowUpload] = useState(false)
  const [uploadDoneToast, setUploadDoneToast] = useState(false)

  const { data: raid } = useQuery<Raid>({
    queryKey: ['user-raid', id],
    queryFn: () => raidApi.getUserRaidDetail(id!).then((r) => r.data),
    enabled: !!id,
  })

  const { data: photosData } = useQuery<{ photos: ChatPhotoResponse[] }>({
    queryKey: ['user-raid', id, 'photos'],
    queryFn: () => raidApi.getUserRaidPhotos(id!).then((r) => ({ photos: r.data.photos })),
    enabled: !!id,
  })

  if (!raid) {
    return (
      <div className="flex flex-col min-h-full bg-gray-50 animate-pulse">
        <div className="h-14 bg-white border-b border-gray-100" />
        <div className="h-[140px] bg-gray-200" />
        <div className="px-4 py-4 space-y-3">
          <div className="h-20 bg-white rounded-2xl" />
          <div className="h-32 bg-white rounded-2xl" />
        </div>
      </div>
    )
  }

  const photos = photosData?.photos ?? []
  const bannerGradient = BANNER_GRADIENTS[raid.raidId.charCodeAt(raid.raidId.length - 1) % BANNER_GRADIENTS.length]

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      {/* Header */}
      <header className="flex items-center h-14 px-4 bg-white border-b border-gray-100">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <div className="flex-1 min-w-0">
          <p className="text-[15px] font-extrabold text-gray-900 truncate">{raid.title}</p>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto pb-24">
        {/* Banner */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={0}
          className="relative h-[140px] flex items-center justify-center overflow-hidden"
          style={{ background: bannerGradient }}
        >
          <motion.span
            className="text-[56px]"
            animate={{ y: [0, -5, 0], rotate: [0, 3, -3, 0] }}
            transition={{ duration: 4, repeat: Infinity, ease: 'easeInOut' }}
          >
            {raid.emoji ?? '🌊'}
          </motion.span>
          <div className="absolute bottom-4 left-5 right-5">
            <p className="text-[16px] font-extrabold text-white drop-shadow-sm">{raid.title}</p>
            <p className="text-[12px] font-semibold text-white/80 mt-0.5">👤 by {raid.hostNickname ?? '알 수 없음'}</p>
          </div>
          <div className="absolute top-3 right-4 bg-white/20 backdrop-blur-sm rounded-full px-3 py-1 text-[10px] font-bold text-white">
            종료 ✓
          </div>
        </motion.div>

        {/* Stats cards */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={1}
          className="grid grid-cols-3 gap-2.5 px-4 py-4"
        >
          <div className="bg-primary-50 rounded-2xl py-4 text-center">
            <p className="text-[20px] font-extrabold text-primary-600">{raid.participantCount}명</p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">참여자</p>
          </div>
          <div className="bg-white rounded-2xl py-4 text-center border border-gray-100 shadow-card">
            <p className="text-[13px] font-extrabold text-gray-900 leading-tight">{formatDate(raid.scheduledAt)}</p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">일시</p>
          </div>
          <div className="bg-white rounded-2xl py-4 px-2 text-center border border-gray-100 shadow-card">
            <p className="text-[13px] font-extrabold text-gray-900 leading-tight truncate">{raid.location}</p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">장소</p>
          </div>
        </motion.div>

        {/* Description */}
        {raid.description && (
          <motion.div
            variants={fadeUp} initial="hidden" animate="visible" custom={2}
            className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5 mb-3"
          >
            <h3 className="text-[15px] font-extrabold text-gray-900 mb-3">레이드 소개</h3>
            <p className="text-[13px] font-semibold text-gray-500 leading-[1.8] bg-gray-50 rounded-xl p-4">
              {raid.description}
            </p>
          </motion.div>
        )}

        {/* Photos */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={3}
          className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5 mb-3"
        >
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-[15px] font-extrabold text-gray-900">클린업 사진</h3>
            <div className="flex items-center gap-2">
              <span className="text-[11px] font-semibold text-gray-300">{photos.length}장</span>
              {isLoggedIn && (
                <button
                  onClick={() => setShowUpload(true)}
                  className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-primary-500 text-white text-[11px] font-bold active:scale-95 transition-transform"
                >
                  <Plus size={12} /> 사진 올리기
                </button>
              )}
            </div>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {photos.map((photo) => (
              <div key={photo.photoId} className="relative aspect-square rounded-xl overflow-hidden bg-gray-100">
                <img src={photo.imageUrl} alt="" className="w-full h-full object-cover" loading="lazy" />
                {photo.visibility === 'PARTICIPANTS_ONLY' && (
                  <div className="absolute top-1.5 right-1.5 bg-black/50 backdrop-blur-sm rounded-md px-1.5 py-0.5 text-[9px] font-bold text-white">🔒</div>
                )}
              </div>
            ))}
            {/* 업로드 추가 칸 */}
            {isLoggedIn && (
              <button
                onClick={() => setShowUpload(true)}
                className="aspect-square rounded-xl border-2 border-dashed border-gray-200 flex flex-col items-center justify-center gap-1 text-gray-300 active:bg-gray-50 transition-colors"
              >
                <Plus size={20} strokeWidth={1.5} />
                <span className="text-[10px] font-semibold">추가</span>
              </button>
            )}
            {photos.length === 0 && !isLoggedIn && (
              <>
                {[{ emoji: '🌿', bg: 'bg-mint-50' }, { emoji: '🐢', bg: 'bg-ocean-50' }, { emoji: '♻️', bg: 'bg-amber-50' }].map((item, i) => (
                  <div key={i} className={`aspect-square rounded-xl flex items-center justify-center text-2xl ${item.bg}`}>{item.emoji}</div>
                ))}
              </>
            )}
          </div>
        </motion.div>

        {/* Participants */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={4}
          className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5"
        >
          <h3 className="text-[15px] font-extrabold text-gray-900 mb-3">참여자</h3>
          <div className="flex flex-wrap gap-2">
            {[
              { name: raid.hostNickname ?? '호스트', isHost: true },
              { name: '바다지킴이', isHost: false },
              { name: '초록이', isHost: false },
            ].map((member, i) => (
              <div
                key={i}
                className={`flex items-center gap-1.5 px-3 py-2 rounded-xl text-[12px] font-bold ${
                  member.isHost
                    ? 'bg-primary-50 text-primary-700 border border-primary-200'
                    : 'bg-gray-50 text-gray-600 border border-gray-100'
                }`}
              >
                <TurtleIcon size={16} />
                {member.name}
                {member.isHost && (
                  <span className="text-[9px] bg-primary-500 text-white px-1.5 py-0.5 rounded-full">주최</span>
                )}
              </div>
            ))}
          </div>
        </motion.div>
      </div>

      {/* 사진 업로드 시트 */}
      <UploadSheet
        open={showUpload}
        raidId={id!}
        raidType="CITIZEN"
        lat={raid.lat}
        lng={raid.lng}
        onClose={() => setShowUpload(false)}
        onSuccess={() => {
          setShowUpload(false)
          setUploadDoneToast(true)
          setTimeout(() => setUploadDoneToast(false), 3000)
        }}
      />

      {/* 업로드 완료 토스트 */}
      <AnimatePresence>
        {uploadDoneToast && (
          <motion.div
            initial={{ opacity: 0, y: 20, x: '-50%' }}
            animate={{ opacity: 1, y: 0, x: '-50%' }}
            exit={{ opacity: 0, y: 20, x: '-50%' }}
            transition={{ type: 'spring', stiffness: 400, damping: 28 }}
            className="fixed bottom-8 left-1/2 z-50 bg-gray-900 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2 whitespace-nowrap"
          >
            <Check size={15} className="text-primary-400" />
            사진이 올라갔어요!
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

