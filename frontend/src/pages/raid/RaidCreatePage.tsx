import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { ChevronLeft, MapPin } from 'lucide-react'
import { raidApi } from '@/api/raid'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import { isKakaoKeySet, loadKakaoMapSDK } from '@/utils/kakaoMap'
import backgroundPng from '@/assets/background.png'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { delay: i * 0.06, duration: 0.4 },
  }),
}

interface SelectedCoords {
  lat: number
  lng: number
}

function MapPickerModal({
  open,
  initialCoords,
  onClose,
  onConfirm,
}: {
  open: boolean
  initialCoords: SelectedCoords | null
  onClose: () => void
  onConfirm: (coords: SelectedCoords) => void
}) {
  const containerRef = useRef<HTMLDivElement>(null)

  const [picked, setPicked] = useState<SelectedCoords | null>(initialCoords)
  const hasMapKey = isKakaoKeySet()

  useEffect(() => {
    if (!open) return

    if (!hasMapKey) return

    loadKakaoMapSDK()
      .then(() => {
        if (!containerRef.current) return

        const center = initialCoords
          ? new window.kakao.maps.LatLng(initialCoords.lat, initialCoords.lng)
          : new window.kakao.maps.LatLng(35.1595, 126.8526)

        const map = new window.kakao.maps.Map(containerRef.current, {
          center,
          level: 4,
        })
        let marker: { setPosition: (latLng: unknown) => void } | null = null

        if (initialCoords) {
          marker = new window.kakao.maps.Marker({
            position: center,
            map,
          })
        }

        window.kakao.maps.event.addListener(map, 'click', (mouseEvent: { latLng: { getLat: () => number; getLng: () => number } }) => {
          const latlng = mouseEvent.latLng
          const next = { lat: latlng.getLat(), lng: latlng.getLng() }
          setPicked(next)

          if (!marker) {
            marker = new window.kakao.maps.Marker({
              position: latlng,
              map,
            })
          } else {
            marker.setPosition(latlng)
          }
        })

      })
      .catch(() => {})
  }, [open, initialCoords, hasMapKey])

  const selectedCoords = picked ?? initialCoords

  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 bg-black/45 z-50"
            onClick={onClose}
          />
          <div className="fixed inset-0 z-50 flex items-center justify-center px-4">
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30 }}
            transition={{ type: 'spring', stiffness: 320, damping: 30 }}
            className="z-50 w-full max-w-[390px] overflow-hidden rounded-2xl bg-white shadow-float"
          >
            <div className="px-4 py-3 border-b border-gray-100">
              <p className="text-[14px] font-extrabold text-gray-900">지도에서 장소 선택</p>
              <p className="text-[11px] font-semibold text-gray-400 mt-0.5">지도를 눌러 정확한 위치를 지정하세요.</p>
            </div>

            <div className="relative h-[280px] bg-gray-100">
              <div ref={containerRef} className="w-full h-full" />
              {!hasMapKey && (
                <div className="absolute inset-0 flex items-center justify-center px-5 text-center bg-gray-100">
                  <p className="text-[11px] font-semibold text-gray-500">지도를 불러올 수 없어요. 키 설정을 확인해주세요.</p>
                </div>
              )}
            </div>

            <div className="px-4 py-3 border-t border-gray-100">
              <p className="text-[11px] font-semibold text-gray-500 mb-2">
                {picked
                  ? `선택 좌표: ${picked.lat.toFixed(6)}, ${picked.lng.toFixed(6)}`
                  : '아직 좌표가 선택되지 않았어요.'}
              </p>

              <div className="grid grid-cols-2 gap-2">
                <button
                  onClick={onClose}
                  className="py-2.5 rounded-xl bg-gray-100 text-gray-600 text-[12px] font-bold"
                >
                  취소
                </button>
                <button
                  onClick={() => selectedCoords && onConfirm(selectedCoords)}
                  disabled={!selectedCoords}
                  className="py-2.5 rounded-xl bg-primary-500 text-white text-[12px] font-bold disabled:opacity-50"
                >
                  위치 확정
                </button>
              </div>
            </div>
          </motion.div>
          </div>
        </>
      )}
    </AnimatePresence>
  )
}

export default function RaidCreatePage() {
  const navigate = useNavigate()

  const [title, setTitle] = useState('')
  const [startAt, setStartAt] = useState('')
  const [endAt, setEndAt] = useState('')
  const [location, setLocation] = useState('')
  const [coords, setCoords] = useState<SelectedCoords | null>(null)
  const [target, setTarget] = useState(20)
  const [description, setDescription] = useState('')
  const [showSuccess, setShowSuccess] = useState(false)
  const [showMapPicker, setShowMapPicker] = useState(false)

  const isValid = title.trim() && startAt && endAt && location.trim() && description.trim() && coords

  const createMutation = useMutation({
    mutationFn: () => {
      if (!coords) throw new Error('coords required')
      return raidApi.createUserRaid({
        title: title.trim(),
        description: description.trim(),
        location: location.trim(),
        lat: coords.lat,
        lng: coords.lng,
        scheduledAt: new Date(startAt).toISOString(),
        endsAt: new Date(endAt).toISOString(),
        targetCount: target,
      })
    },
    onSuccess: () => setShowSuccess(true),
  })

  function handleSubmit() {
    if (!isValid || createMutation.isPending) return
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
        <h1 className="text-[15px] font-extrabold text-gray-900">클린업 만들기</h1>
      </header>

      <div className="relative z-10 flex-1 overflow-y-auto px-4 py-4 pb-28">
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={0}
          className="mb-5 flex items-center gap-2 rounded-[20px] border border-white/45 bg-white/58 px-4 py-3 backdrop-blur-lg shadow-[0_18px_40px_rgba(15,23,42,0.06)]"
        >
          <TurtleIcon size={18} />
          <span className="text-[12px] font-bold text-turtle-eye">로그인된 사용자만 클린업을 만들 수 있어요</span>
        </motion.div>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={1} className="mb-4">
          <label className="text-[12px] font-bold text-gray-900 mb-1.5 block">
            클린업 이름 <span className="text-red-400">*</span>
          </label>
          <input
            type="text"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="예: 충장로 봄맞이 클린데이"
            className="w-full rounded-2xl border border-white/45 bg-white/70 px-3.5 py-3 text-[13px] font-semibold text-gray-900 outline-none backdrop-blur-md transition-colors focus:border-primary-400"
          />
        </motion.div>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={2} className="mb-4">
          <label className="text-[12px] font-bold text-gray-900 mb-1.5 block">
            클린업 시간 <span className="text-red-400">*</span>
          </label>
          <div className="flex gap-2">
            <div className="flex-1">
              <p className="text-[10px] font-semibold text-gray-400 mb-1">시작</p>
              <input
                type="datetime-local"
                value={startAt}
                onChange={(e) => setStartAt(e.target.value)}
                className="w-full rounded-2xl border border-white/45 bg-white/70 px-3 py-2.5 text-[12px] font-semibold outline-none backdrop-blur-md transition-colors focus:border-primary-400"
              />
            </div>
            <div className="flex-1">
              <p className="text-[10px] font-semibold text-gray-400 mb-1">종료</p>
              <input
                type="datetime-local"
                value={endAt}
                onChange={(e) => setEndAt(e.target.value)}
                className="w-full rounded-2xl border border-white/45 bg-white/70 px-3 py-2.5 text-[12px] font-semibold outline-none backdrop-blur-md transition-colors focus:border-primary-400"
              />
            </div>
          </div>
        </motion.div>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={3} className="mb-4">
          <label className="text-[12px] font-bold text-gray-900 mb-1.5 block">
            클린업 장소 <span className="text-red-400">*</span>
          </label>
          <input
            type="text"
            value={location}
            onChange={(e) => setLocation(e.target.value)}
            placeholder="예: 광주 동구 충장로 일대"
            className="w-full rounded-2xl border border-white/45 bg-white/70 px-3.5 py-3 text-[13px] font-semibold text-gray-900 outline-none backdrop-blur-md transition-colors focus:border-primary-400"
          />
          <button
            onClick={() => setShowMapPicker(true)}
            className="mt-1.5 w-full rounded-2xl border border-dashed border-white/55 bg-white/64 py-2.5 text-[12px] font-bold text-gray-500 backdrop-blur-md"
          >
            <MapPin size={14} className="inline -mt-0.5" /> 지도에서 장소 선택하기
          </button>
          <p className="text-[10px] font-semibold text-gray-400 mt-1">
            {coords
              ? `선택된 좌표: ${coords.lat.toFixed(6)}, ${coords.lng.toFixed(6)}`
              : '지도를 열어 위치를 선택해주세요'}
          </p>
        </motion.div>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={4} className="mb-4">
          <label className="text-[12px] font-bold text-gray-900 mb-1.5 block">
            목표 인원 <span className="text-red-400">*</span>
          </label>
          <div className="flex items-center gap-3">
            <button
              onClick={() => setTarget((t) => Math.max(5, t - 5))}
              className="flex h-9 w-9 items-center justify-center rounded-full border border-white/45 bg-white/72 text-[18px] font-bold text-gray-500 backdrop-blur-md"
            >
              -
            </button>
            <div className="flex-1 text-center">
              <span className="text-[22px] font-extrabold text-gray-900">{target}</span>
              <span className="text-[13px] font-semibold text-gray-500 ml-1">명</span>
            </div>
            <button
              onClick={() => setTarget((t) => Math.min(200, t + 5))}
              className="flex h-9 w-9 items-center justify-center rounded-full border border-emerald-200 bg-emerald-50/85 text-[18px] font-bold text-primary-600"
            >
              +
            </button>
          </div>
          <input
            type="range"
            min={5}
            max={200}
            step={5}
            value={target}
            onChange={(e) => setTarget(Number(e.target.value))}
            className="w-full mt-2 accent-primary-500"
          />
        </motion.div>

        <motion.div variants={fadeUp} initial="hidden" animate="visible" custom={5} className="mb-6">
          <label className="text-[12px] font-bold text-gray-900 mb-1.5 block">
            클린업 소개 <span className="text-red-400">*</span>
          </label>
          <textarea
            value={description}
            onChange={(e) => setDescription(e.target.value.slice(0, 200))}
            placeholder="클린업에 대해 소개해 주세요.&#10;어떤 장소에서, 어떤 활동을 하는지 알려주세요!"
            rows={4}
            className="w-full resize-none rounded-2xl border border-white/45 bg-white/70 px-3.5 py-3 text-[13px] font-semibold leading-relaxed text-gray-900 outline-none backdrop-blur-md transition-colors focus:border-primary-400"
          />
          <p className="text-[10px] font-semibold text-gray-400 text-right mt-1">{description.length} / 200자</p>
        </motion.div>

        <motion.button
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={6}
          whileTap={isValid ? { scale: 0.97 } : {}}
          onClick={handleSubmit}
          disabled={!isValid || createMutation.isPending}
          className={`w-full py-4 rounded-xl text-[15px] font-extrabold transition-all ${
            isValid
              ? 'bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 text-white shadow-[0_14px_32px_rgba(16,185,129,0.24)]'
              : 'bg-gray-100 text-gray-300 cursor-not-allowed'
          }`}
        >
          {createMutation.isPending ? '생성 중...' : '클린업 만들기 🐢'}
        </motion.button>
      </div>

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

      <MapPickerModal
        open={showMapPicker}
        initialCoords={coords}
        onClose={() => setShowMapPicker(false)}
        onConfirm={(picked) => {
          setCoords(picked)
          setShowMapPicker(false)
        }}
      />
    </div>
  )
}
