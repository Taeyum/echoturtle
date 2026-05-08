import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { ChevronLeft, MapPin, MessageCircle } from 'lucide-react'
import { recordApi } from '@/api/record'
import { raidApi } from '@/api/raid'
import ChatSheet from '@/components/modals/ChatSheet'
import { TRASH_CATEGORIES } from '@/constants/turtle'
import HeatmapSection from '@/components/record/HeatmapSection'
import type { HeatmapPoint, Raid, TrashCategory } from '@/types'
import { isRaidChatClosed } from '@/utils/raidTiming'

const CATEGORY_STYLES: Record<string, { emoji: string; bg: string; bar: string }> = {
  cigarette: { emoji: '🚬', bg: 'bg-amber-50', bar: 'bg-amber-400' },
  plastic: { emoji: '🧴', bg: 'bg-blue-50', bar: 'bg-blue-400' },
  can: { emoji: '🥤', bg: 'bg-mint-50', bar: 'bg-primary-500' },
  vinyl: { emoji: '🛍️', bg: 'bg-purple-50', bar: 'bg-purple-400' },
  general: { emoji: '🗑️', bg: 'bg-gray-100', bar: 'bg-gray-400' },
}

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.08, duration: 0.5, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

const TRASH_TYPE_MAP: Record<string, string | undefined> = {
  all: undefined,
  cigarette: 'CIGARETTE',
  plastic: 'PLASTIC',
  can: 'CAN',
  vinyl: 'VINYL',
  general: 'GENERAL',
}

export default function RecordDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const [category, setCategory] = useState('all')
  const [showChat, setShowChat] = useState(false)

  const { data: raid } = useQuery<Raid>({
    queryKey: ['raid', id],
    queryFn: () => raidApi.getDetail(id!).then((r) => r.data),
    enabled: !!id,
  })

  const { data: heatmapDetail, isLoading: heatmapLoading } = useQuery({
    queryKey: ['record', 'official', id, 'heatmap', category],
    queryFn: () =>
      recordApi.getOfficialHeatmap(id!, {
        trashType: TRASH_TYPE_MAP[category],
      }).then((r) => r.data),
    enabled: !!id,
  })

  const uncollectedDisplay = heatmapLoading
    ? '...'
    : (heatmapDetail?.summary.uncollected ?? '-')

  if (!raid) {
    return (
      <div className="flex flex-col min-h-full bg-gray-50 animate-pulse">
        <div className="h-14 bg-white border-b border-gray-100" />
        <div className="h-[220px] bg-gray-200" />
        <div className="px-4 py-4 space-y-3">
          <div className="h-24 bg-white rounded-2xl" />
          <div className="h-48 bg-white rounded-2xl" />
        </div>
      </div>
    )
  }

  const formatDate = (d: string) =>
    new Date(d).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric' })
  const canOpenChat = !isRaidChatClosed(raid)

  const heatmapPoints: HeatmapPoint[] = (heatmapDetail?.tiles ?? []).map((tile) => ({
    lat: tile.latitude,
    lng: tile.longitude,
    weight: tile.count,
    category: (category === 'all' ? 'general' : category) as TrashCategory,
  }))

  const breakdown = (heatmapDetail?.collectionByType ?? []).map((item) => ({
    category: item.type.toLowerCase(),
    label: TRASH_CATEGORIES.find((entry) => entry.value === item.type.toLowerCase())?.label ?? item.type,
    count: item.count,
  }))
  const maxCount = Math.max(...breakdown.map((b) => b.count), 1)

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      <header className="flex items-center h-14 px-4 bg-white border-b border-gray-100">
        <button onClick={() => navigate(-1)} className="mr-3">
          <ChevronLeft size={22} className="text-gray-600" />
        </button>
        <div className="flex-1 min-w-0">
          <p className="text-[15px] font-extrabold text-gray-900 truncate">{heatmapDetail?.raidTitle ?? raid.title}</p>
          <p className="text-[10px] font-semibold text-gray-400">{formatDate(raid.scheduledAt)}</p>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto pb-24">
        {canOpenChat && (
          <motion.div
            variants={fadeUp} initial="hidden" animate="visible" custom={0}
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
                  플로깅 종료 후 6시간 동안 대화를 이어갈 수 있어요.
                </p>
              </div>
              <span className="flex h-10 w-10 items-center justify-center rounded-full bg-white text-emerald-600">
                <MessageCircle size={18} />
              </span>
            </button>
          </motion.div>
        )}

        <HeatmapSection center={{ lat: raid.lat, lng: raid.lng }} points={heatmapPoints} />

        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={1}
          className="flex gap-2 px-4 py-3 overflow-x-auto scrollbar-hide bg-white"
        >
          {TRASH_CATEGORIES.map((c) => (
            <button
              key={c.value}
              onClick={() => setCategory(c.value)}
              className={`px-3.5 py-2 rounded-xl text-[12px] font-bold whitespace-nowrap transition-all flex-shrink-0 ${
                category === c.value
                  ? 'bg-primary-500 text-white shadow-sm'
                  : 'bg-gray-100 text-gray-500 hover:bg-gray-200'
              }`}
            >
              {c.label}
            </button>
          ))}
        </motion.div>

        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={2}
          className="grid grid-cols-3 gap-2.5 px-4 py-3"
        >
          {[
            { value: heatmapDetail?.summary.totalCount ?? raid.collectedCount, label: '수거 건수', color: 'text-primary-600', bg: 'bg-primary-50' },
            { value: heatmapDetail?.summary.participants ?? raid.participantCount, label: '참여자 수', color: 'text-ocean-600', bg: 'bg-ocean-50' },
            { value: uncollectedDisplay, label: '미수거', color: 'text-red-500', bg: 'bg-red-50' },
          ].map((s) => (
            <div key={s.label} className={`${s.bg} rounded-2xl py-4 text-center`}>
              <p className={`text-[22px] font-extrabold leading-none ${s.color}`}>{s.value}</p>
              <p className="text-[10px] font-bold text-gray-400 mt-1.5">{s.label}</p>
            </div>
          ))}
        </motion.div>

        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={3}
          className="mx-4 bg-white rounded-2xl border border-gray-100 shadow-card p-5"
        >
          <h3 className="text-[15px] font-extrabold text-gray-900 mb-4">종류별 수거량</h3>
          <div className="space-y-4">
            {breakdown.map((item, idx) => {
              const style = CATEGORY_STYLES[item.category]
              const width = (item.count / maxCount) * 100
              return (
                <motion.div
                  key={item.category}
                  initial={{ opacity: 0, x: -20 }}
                  animate={{ opacity: 1, x: 0 }}
                  transition={{ delay: 0.4 + idx * 0.1 }}
                  className="flex items-center gap-3"
                >
                  <div className={`w-10 h-10 rounded-xl flex items-center justify-center text-[20px] flex-shrink-0 ${style?.bg ?? 'bg-gray-100'}`}>
                    {style?.emoji ?? '🗑️'}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between mb-1.5">
                      <span className="text-[13px] font-bold text-gray-800">{item.label}</span>
                      <span className="text-[14px] font-extrabold text-gray-900">{item.count}</span>
                    </div>
                    <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
                      <motion.div
                        className={`h-full rounded-full ${style?.bar ?? 'bg-gray-400'}`}
                        initial={{ width: 0 }}
                        animate={{ width: `${width}%` }}
                        transition={{ duration: 0.8, ease: 'easeOut', delay: 0.5 + idx * 0.1 }}
                      />
                    </div>
                  </div>
                </motion.div>
              )
            })}
          </div>
        </motion.div>

        <motion.div
          variants={fadeUp} initial="hidden" animate="visible" custom={4}
          className="mx-4 mt-3 bg-white rounded-2xl border border-gray-100 shadow-card p-5"
        >
          <h3 className="text-[15px] font-extrabold text-gray-900 mb-2">장소</h3>
          <p className="text-[13px] font-semibold text-gray-500">
            <MapPin size={13} className="inline -mt-0.5" /> {raid.location}
          </p>
        </motion.div>
      </div>

      <ChatSheet open={showChat} raid={raid} onClose={() => setShowChat(false)} />
    </div>
  )
}
