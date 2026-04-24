import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { raidApi } from '@/api/raid'
import { buildRoute } from '@/constants/routes'
import { MapPin } from 'lucide-react'
import type { Raid, PagedResponse } from '@/types'

function formatDate(d: string) {
  const date = new Date(d)
  const month = date.getMonth() + 1
  const day = date.getDate()
  return `${month}월 ${day}일`
}

function timeAgo(d: string) {
  const diff = Date.now() - new Date(d).getTime()
  const days = Math.floor(diff / 86400000)
  if (days === 0) return '오늘'
  if (days === 1) return '어제'
  if (days < 7) return `${days}일 전`
  if (days < 30) return `${Math.floor(days / 7)}주 전`
  return `${Math.floor(days / 30)}개월 전`
}

const listItem = {
  hidden: { opacity: 0, y: 16 },
  visible: (i: number) => ({
    opacity: 1, y: 0,
    transition: { delay: i * 0.05, duration: 0.4, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

export default function RecordListPage() {
  const navigate = useNavigate()
  const [tab, setTab] = useState<'official' | 'user'>('official')

  const { data: officialData, isLoading: loadingOfficial } = useQuery<PagedResponse<Raid>>({
    queryKey: ['raids', 'ended'],
    queryFn: () => raidApi.getList({ status: 'ended', page: 1, size: 50 }).then((r) => r.data),
  })

  const { data: userData, isLoading: loadingUser } = useQuery<PagedResponse<Raid>>({
    queryKey: ['user-raids', 'ended'],
    queryFn: () => raidApi.getUserRaidList({ status: 'ended', page: 1, size: 50 }).then((r) => r.data),
  })

  const officialRaids = officialData?.items ?? []
  const userRaids = userData?.items ?? []
  const isLoading = tab === 'official' ? loadingOfficial : loadingUser
  const raids = tab === 'official' ? officialRaids : userRaids

  // 통계
  const totalCollected = officialRaids.reduce((s, r) => s + r.collectedCount, 0)
  const officialParticipants = officialRaids.reduce((s, r) => s + r.participantCount, 0)
  const userParticipants = userRaids.reduce((s, r) => s + r.participantCount, 0)

  return (
    <div className="flex flex-col min-h-full bg-gray-50">
      {/* Header */}
      <header className="flex items-center justify-between h-14 px-4 bg-white border-b border-gray-100">
        <h1 className="text-[16px] font-extrabold text-gray-900">클린업 기록</h1>
      </header>

      {/* Summary card */}
      <motion.div
        initial={{ opacity: 0, y: -10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5 }}
        className="mx-4 mt-4 rounded-2xl p-5 text-white text-center"
        style={{ background: tab === 'official' ? 'linear-gradient(135deg, #0F6E56, #1D9E75)' : 'linear-gradient(135deg, #5b21b6, #7c3aed)' }}
      >
        <div className="flex items-center justify-center mb-4">
          <span className="text-[12px] font-bold text-white/70">지금까지의 기록</span>
        </div>
        {tab === 'official' ? (
          <div className="grid grid-cols-3">
            <div>
              <p className="text-[26px] font-extrabold leading-none">{totalCollected.toLocaleString()}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">총 수거량</p>
            </div>
            <div className="border-x border-white/15">
              <p className="text-[26px] font-extrabold leading-none">{officialRaids.length}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">총 클린업</p>
            </div>
            <div>
              <p className="text-[26px] font-extrabold leading-none">{officialParticipants.toLocaleString()}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">총 참여자</p>
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-3">
            <div>
              <p className="text-[26px] font-extrabold leading-none">{userRaids.length}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">총 클린업</p>
            </div>
            <div className="border-x border-white/15">
              <p className="text-[26px] font-extrabold leading-none">{userParticipants.toLocaleString()}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">총 참여자</p>
            </div>
            <div>
              <p className="text-[26px] font-extrabold leading-none">{new Set(userRaids.map((r) => r.hostNickname)).size}</p>
              <p className="text-[11px] font-semibold text-white/60 mt-1">주최자 수</p>
            </div>
          </div>
        )}
      </motion.div>

      {/* Tabs */}
      <div className="flex mx-4 mt-4 bg-gray-100 rounded-xl p-1">
        {[
          { key: 'official' as const, emoji: '🐢', label: '거북이 클린업', count: officialRaids.length },
          { key: 'user' as const, emoji: '👥', label: '시민 클린업', count: userRaids.length },
        ].map((t) => (
          <button
            key={t.key}
            onClick={() => setTab(t.key)}
            className={`flex-1 text-center py-2 rounded-lg text-[12px] font-bold transition-all relative ${
              tab === t.key
                ? 'bg-white text-gray-900 shadow-sm'
                : 'text-gray-400'
            }`}
          >
            <span className="text-[15px] mr-1">{t.emoji}</span>{t.label}
            <span className={`ml-1 text-[10px] ${tab === t.key ? 'text-primary-500' : 'text-gray-300'}`}>
              {t.count}
            </span>
          </button>
        ))}
      </div>

      {/* List */}
      <div className="flex-1 px-4 pt-3 pb-24">
        <AnimatePresence mode="wait">
          <motion.div
            key={tab}
            initial={{ opacity: 0, x: tab === 'official' ? -20 : 20 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0, x: tab === 'official' ? 20 : -20 }}
            transition={{ duration: 0.25 }}
          >
            {isLoading ? (
              <div className="space-y-3">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="bg-white rounded-2xl h-20 animate-pulse border border-gray-100" />
                ))}
              </div>
            ) : raids.length === 0 ? (
              <div className="flex flex-col items-center justify-center py-20 text-center">
                <span className="text-4xl mb-3">📋</span>
                <p className="text-[14px] font-bold text-gray-400">아직 기록이 없어요</p>
                <p className="text-[12px] font-medium text-gray-300 mt-1">클린업에 참여하면 기록이 쌓여요</p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {raids.map((raid, i) => (
                  <motion.div
                    key={raid.raidId}
                    variants={listItem}
                    initial="hidden"
                    animate="visible"
                    custom={i}
                    onClick={() => {
                      if (tab === 'official') navigate(buildRoute.recordDetail(raid.raidId))
                      else navigate(buildRoute.userRecord(raid.raidId))
                    }}
                    className="bg-white rounded-2xl border border-gray-100 p-4 cursor-pointer hover:shadow-card active:scale-[0.98] transition-all"
                  >
                    <div>
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2 mb-0.5">
                          <p className="text-[14px] font-extrabold text-gray-900 truncate">{raid.title}</p>
                          <span className="text-[10px] font-semibold text-gray-300 flex-shrink-0">{timeAgo(raid.scheduledAt)}</span>
                        </div>
                        <p className="text-[11px] font-semibold text-gray-400 truncate">
                          {tab === 'official'
                            ? `${formatDate(raid.scheduledAt)} · ${raid.location}`
                            : `${formatDate(raid.scheduledAt)} · by ${raid.hostNickname ?? '알 수 없음'}`
                          }
                        </p>
                      </div>
                    </div>

                    {/* Bottom stats */}
                    <div className="flex items-center gap-4 mt-3 pt-3 border-t border-gray-50">
                      {tab === 'official' ? (
                        <>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px]">♻️</span>
                            <span className="text-[12px] font-bold text-primary-600">{raid.collectedCount}개 수거</span>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px] grayscale opacity-50">👥</span>
                            <span className="text-[12px] font-semibold text-gray-400">{raid.participantCount}명 참여</span>
                          </div>
                        </>
                      ) : (
                        <>
                          <div className="flex items-center gap-1.5">
                            <span className="text-[11px] grayscale opacity-50">👥</span>
                            <span className="text-[12px] font-bold text-primary-600">{raid.participantCount}명 참여</span>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <MapPin size={11} className="text-gray-300" />
                            <span className="text-[12px] font-semibold text-gray-400 truncate">{raid.location}</span>
                          </div>
                        </>
                      )}
                      <span className="ml-auto text-gray-300 text-[14px]">›</span>
                    </div>
                  </motion.div>
                ))}
              </div>
            )}
          </motion.div>
        </AnimatePresence>
      </div>
    </div>
  )
}

