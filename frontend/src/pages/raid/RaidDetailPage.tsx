import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, MapPin, Check } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import QrScannerSheet from '@/components/modals/QrScannerSheet'
import QrCertModal from '@/components/modals/QrCertModal'
import ChatSheet from '@/components/modals/ChatSheet'
import type { Raid, VerifyResponse } from '@/types'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1, y: 0,
    transition: { delay: i * 0.08, duration: 0.5 },
  }),
}

function formatTime(d: string) {
  return new Date(d).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', hour12: false })
}

function formatDate(d: string) {
  return new Date(d).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric' })
}

export default function RaidDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())

  const [showScanner, setShowScanner] = useState(false)
  const [showChat, setShowChat] = useState(false)
  const [verifyResult, setVerifyResult] = useState<VerifyResponse | null>(null)
  const [applyDone, setApplyDone] = useState(false)

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', id],
    queryFn: async () => {
      try {
        const res = await raidApi.getDetail(id!)
        return res.data
      } catch (error) {
        // Route is shared by official/user raids. If official detail is missing, fallback to user detail.
        const status = (error as { response?: { status?: number } }).response?.status
        if (status === 404) {
          const userRaidRes = await raidApi.getUserRaidDetail(id!)
          return userRaidRes.data
        }
        throw error
      }
    },
    enabled: !!id,
  })

  const applyMutation = useMutation({
    mutationFn: () => raidApi.apply(id!),
    onSuccess: () => {
      setApplyDone(true)
      queryClient.invalidateQueries({ queryKey: ['raid', id] })
      queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
    },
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

  const isActive = raid.status === 'active'
  const isScheduled = raid.status === 'scheduled'
  const progress = raid.targetCount > 0 ? Math.min((raid.participantCount / raid.targetCount) * 100, 100) : 0

  let remainingLabel = ''
  if (isActive && raid.endsAt) {
    const diff = new Date(raid.endsAt).getTime() - Date.now()
    if (diff > 0) {
      const h = Math.floor(diff / 3600000)
      const m = Math.floor((diff % 3600000) / 60000)
      remainingLabel = h > 0 ? `${h}h ${m}m` : `${m}m`
    } else {
      remainingLabel = '곧 종료'
    }
  } else if (isScheduled) {
    const diff = Math.ceil((new Date(raid.scheduledAt).getTime() - Date.now()) / 86400000)
    remainingLabel = diff <= 0 ? '오늘' : `D-${diff}`
  }

  const timeStr = isActive && raid.startedAt
    ? `오늘 ${formatTime(raid.startedAt)}~${raid.endsAt ? formatTime(raid.endsAt) : ''}`
    : formatDate(raid.scheduledAt)

  function handleQR() {
    setShowScanner(true)
  }

  function handleApply() {
    if (!isLoggedIn) { navigate(ROUTES.LOGIN); return }
    applyMutation.mutate()
  }

  function handleVerifySuccess(result: VerifyResponse) {
    setShowScanner(false)
    setVerifyResult(result)
    queryClient.invalidateQueries({ queryKey: ['my-turtle'] })
    queryClient.invalidateQueries({ queryKey: ['me', 'raids'] })
  }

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
        <span className={`px-2.5 py-1 rounded-full text-[10px] font-bold ${
          isActive ? 'bg-primary-50 text-primary-700' : 'bg-gray-100 text-gray-500'
        }`}>
          {isActive ? '진행 중' : isScheduled ? '예정' : '종료'}
        </span>
      </header>

      <div className="flex-1 overflow-y-auto pb-24">
        {/* Banner */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={0}
          className="relative h-[140px] flex items-center justify-center"
          style={{ background: 'linear-gradient(135deg, #0F6E56, #1D9E75)' }}
        >
          <motion.span
            className="text-[56px]"
            animate={{ y: [0, -5, 0] }}
            transition={{ duration: 3, repeat: Infinity, ease: 'easeInOut' }}
          >
            {raid.emoji ?? '🌿'}
          </motion.span>
          <div className="absolute bottom-4 left-5 right-5">
            <p className="text-[15px] font-extrabold text-white">{raid.title}</p>
            <p className="text-[11px] font-semibold text-white/80">
              <MapPin size={12} className="inline -mt-0.5" /> {raid.location} · {timeStr}
            </p>
          </div>
        </motion.div>

        {/* Stats */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={1}
          className="grid grid-cols-3 gap-2.5 px-4 py-4"
        >
          <div className="bg-primary-50 rounded-2xl py-4 text-center">
            <p className="text-[20px] font-extrabold text-primary-600">{raid.participantCount}</p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">참여자</p>
          </div>
          <div className="bg-white rounded-2xl py-4 text-center border border-gray-100 shadow-card">
            <p className="text-[20px] font-extrabold text-gray-900">{raid.targetCount}</p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">목표 인원</p>
          </div>
          <div className="bg-white rounded-2xl py-4 text-center border border-gray-100 shadow-card">
            <p className={`text-[20px] font-extrabold ${isActive ? 'text-amber-500' : 'text-gray-900'}`}>
              {remainingLabel}
            </p>
            <p className="text-[10px] font-bold text-gray-400 mt-1">
              {isActive ? '남은 시간' : '시작까지'}
            </p>
          </div>
        </motion.div>

        {/* Description */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={2}
          className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5 mb-3"
        >
          <h3 className="text-[15px] font-extrabold text-gray-900 mb-3">클린업 소개</h3>
          {raid.raidType === 'user' && raid.hostNickname && (
            <div className="flex items-center gap-1.5 mb-2">
              <span className="text-[11px] font-bold bg-primary-50 text-primary-700 px-2 py-0.5 rounded-full">
                👤 주최 · {raid.hostNickname}
              </span>
            </div>
          )}
          <p className="text-[13px] font-semibold text-gray-500 leading-[1.8] bg-gray-50 rounded-xl p-4">
            {raid.description || `${raid.location} 일대에서 진행되는 환경 정화 캠페인이에요.\n\n현장에서 QR을 스캔하면 참여 인증과 함께 120점이 적립돼요 🐢`}
          </p>
        </motion.div>

        {/* Progress */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={3}
          className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5 mb-3"
        >
          <h3 className="text-[15px] font-extrabold text-gray-900 mb-3">참여 현황</h3>
          <div className="bg-gray-50 rounded-xl p-4">
            <div className="flex justify-between text-[12px] font-bold text-gray-500 mb-2">
              <span>참여자 {raid.participantCount}명</span>
              <span>목표 {raid.targetCount}명</span>
            </div>
            <div className="h-2 bg-mint-200 rounded-full overflow-hidden">
              <motion.div
                className="h-full rounded-full bg-primary-500"
                initial={{ width: 0 }}
                animate={{ width: `${progress}%` }}
                transition={{ duration: 1, ease: 'easeOut', delay: 0.3 }}
              />
            </div>
            <p className="text-[11px] font-semibold text-primary-600 text-right mt-1.5">
              {Math.round(progress)}% 달성
            </p>
          </div>
        </motion.div>

        {/* Action buttons */}
        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={4}
          className="px-4 flex gap-3"
        >
          {isActive ? (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={handleQR}
                className="flex-[2] py-3.5 rounded-xl bg-primary-500 text-white text-[14px] font-bold shadow-sm"
              >
                📷 QR로 참여 인증하기
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 py-3.5 rounded-xl bg-mint-50 text-turtle-eye text-[13px] font-bold"
              >
                💬 채팅
              </motion.button>
            </>
          ) : isScheduled ? (
            <>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={handleApply}
                disabled={applyDone || applyMutation.isPending}
                className={`flex-[2] py-3.5 rounded-xl text-[14px] font-bold shadow-sm transition-colors ${
                  applyDone
                    ? 'bg-gray-100 text-gray-400'
                    : 'bg-primary-500 text-white'
                }`}
              >
                {applyDone ? (
                  <span className="flex items-center justify-center gap-1.5">
                    <Check size={16} /> 신청 완료
                  </span>
                ) : applyMutation.isPending ? '신청 중...' : '참여 신청하기'}
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.97 }}
                onClick={() => setShowChat(true)}
                className="flex-1 py-3.5 rounded-xl bg-mint-50 text-turtle-eye text-[13px] font-bold"
              >
                💬 채팅
              </motion.button>
            </>
          ) : null}
        </motion.div>
      </div>

      {/* Apply result toast */}
      <AnimatePresence>
        {applyDone && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            className="fixed bottom-24 left-0 right-0 mx-auto w-fit z-40 bg-gray-800 text-white text-[13px] font-semibold px-5 py-3 rounded-full shadow-float flex items-center gap-2"
          >
            <Check size={16} className="text-primary-400" />
            참여 신청이 완료됐어요!
          </motion.div>
        )}
      </AnimatePresence>

      {/* QR Scanner */}
      <QrScannerSheet
        open={showScanner}
        raidId={id!}
        raidType={raid.raidType}
        onClose={() => setShowScanner(false)}
        onSuccess={handleVerifySuccess}
      />

      {/* Cert success modal */}
      <QrCertModal
        open={!!verifyResult}
        result={verifyResult}
        isLoggedIn={isLoggedIn}
        onClose={() => setVerifyResult(null)}
      />

      {/* Chat sheet */}
      <ChatSheet
        open={showChat}
        raid={raid}
        onClose={() => setShowChat(false)}
      />
    </div>
  )
}
