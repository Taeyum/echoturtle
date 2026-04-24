import { useState, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { Camera } from 'lucide-react'
import { userApi } from '@/api/user'
import TurtleIcon from '@/components/common/TurtleIcon'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import { registerPushSubscription, unregisterPushSubscription } from '@/utils/pushSubscription'
import type { User, NotificationSettings } from '@/types'

type MyInfoUser = User & { notificationSettings: NotificationSettings }

/* ─── Toggle ─── */
function Toggle({ value, onChange, disabled = false }: { value: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
  return (
    <button
      onClick={() => onChange(!value)}
      disabled={disabled}
      className="relative w-11 h-6 rounded-full transition-colors duration-200 flex-shrink-0"
      style={{ background: value ? '#1D9E75' : 'rgba(0,0,0,0.08)' }}
    >
      <motion.div
        className="absolute top-[3px] w-[18px] h-[18px] bg-white rounded-full shadow-sm"
        animate={{ left: value ? 21 : 3 }}
        transition={{ type: 'spring', stiffness: 500, damping: 30 }}
      />
    </button>
  )
}

/* ─── Delete modal ─── */
function DeleteModal({ open, onClose, onConfirm, loading }: { open: boolean; onClose: () => void; onConfirm: () => void; loading: boolean }) {
  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            className="fixed inset-0 bg-black/40 z-50" onClick={onClose}
          />
          <motion.div
            initial={{ opacity: 0, scale: 0.95, y: 20 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 20 }}
            className="fixed left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 w-[85%] max-w-[340px] bg-white rounded-2xl p-6 z-50 shadow-float"
          >
            <h3 className="text-[17px] font-extrabold text-gray-900 mb-2">정말 탈퇴하시겠어요?</h3>
            <p className="text-[13px] font-medium text-gray-400 leading-relaxed mb-6">
              탈퇴하면 거북이, 포인트, 뱃지 등<br />모든 데이터가 삭제되며 복구할 수 없어요.
            </p>
            <div className="flex gap-3">
              <button onClick={onClose} className="flex-1 py-3 rounded-xl bg-gray-100 text-[14px] font-bold text-gray-600">취소</button>
              <button onClick={onConfirm} disabled={loading} className="flex-1 py-3 rounded-xl bg-red-500 text-[14px] font-bold text-white">
                {loading ? '처리 중...' : '탈퇴하기'}
              </button>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}

/* ─── Main ─── */
export default function MyInfoPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { user, setUser, logout: storeLogout } = useAuthStore()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [profileImage, setProfileImage] = useState<string | null>(null)
  const [nickname, setNickname] = useState('')
  const [nicknameEditing, setNicknameEditing] = useState(false)
  const [nicknameError, setNicknameError] = useState('')
  const [pushError, setPushError] = useState('')
  const [pushSyncing, setPushSyncing] = useState(false)
  const [showDeleteModal, setShowDeleteModal] = useState(false)

  const { data: userInfo } = useQuery<MyInfoUser>({
    queryKey: ['user', 'me'],
    queryFn: async () => {
      const data = (await userApi.getMe()).data as User & { notificationSettings?: NotificationSettings }
      return {
        ...data,
        notificationSettings: data.notificationSettings ?? { raidStart: true, pointsEarned: true, raidEnd: false },
      }
    },
    select: (data) => {
      if (!nicknameEditing && nickname === '') setNickname(data.nickname)
      return data
    },
  })

  const nicknameMutation = useMutation({
    mutationFn: (name: string) => userApi.updateNickname(name),
    onSuccess: (res) => {
      if (user) setUser({ ...user, nickname: res.data.nickname })
      setNicknameEditing(false)
      setNicknameError('')
      queryClient.invalidateQueries({ queryKey: ['user', 'me'] })
    },
    onError: (err: unknown) => {
      const code = (err as { response?: { data?: { code?: string } } })?.response?.data?.code
      if (code === 'NICKNAME_DUPLICATED') setNicknameError('이미 사용 중인 닉네임이에요')
      else setNicknameError('닉네임 형식이 올바르지 않아요')
    },
  })

  const notifMutation = useMutation({
    mutationFn: (settings: Partial<NotificationSettings>) => userApi.updateNotifications(settings),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['user', 'me'] }),
  })

  const deleteMutation = useMutation({
    mutationFn: () => userApi.deleteAccount(),
    onSuccess: () => { storeLogout(); navigate(ROUTES.LOGIN, { replace: true }) },
  })

  function handleNicknameSave() {
    if (nickname.length < 2 || nickname.length > 10) { setNicknameError('2~10자로 입력해주세요'); return }
    if (/[^가-힣a-zA-Z0-9]/.test(nickname)) { setNicknameError('특수문자는 사용할 수 없어요'); return }
    nicknameMutation.mutate(nickname)
  }

  function handleImageChange(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file || file.size > 5 * 1024 * 1024) return
    const reader = new FileReader()
    reader.onload = (ev) => setProfileImage(ev.target?.result as string)
    reader.readAsDataURL(file)
  }

  async function handleNotificationToggle(key: keyof NotificationSettings, value: boolean) {
    const nextSettings: NotificationSettings = { ...notifSettings, [key]: value }
    const shouldEnablePush = Object.values(nextSettings).some(Boolean)

    setPushError('')
    setPushSyncing(true)
    try {
      if (shouldEnablePush) await registerPushSubscription()
      else await unregisterPushSubscription()
      notifMutation.mutate({ [key]: value })
    } catch (err: unknown) {
      const code = (err as { message?: string })?.message
      if (code === 'NOTIFICATION_PERMISSION_DENIED') setPushError('브라우저 알림 권한이 거부되어 있어요.')
      else if (code === 'VAPID_KEY_NOT_SET') setPushError('푸시 설정 키가 누락되어 있어요. 관리자에게 문의해주세요.')
      else if (code === 'PUSH_NOT_SUPPORTED' || code === 'SERVICE_WORKER_NOT_SUPPORTED') setPushError('현재 브라우저에서 푸시 알림을 지원하지 않아요.')
      else setPushError('푸시 구독 동기화에 실패했어요. 잠시 후 다시 시도해주세요.')
    } finally {
      setPushSyncing(false)
    }
  }

  const notifSettings = userInfo?.notificationSettings ?? { raidStart: true, pointsEarned: true, raidEnd: false }
  const socialLabel = userInfo?.socialProvider === 'kakao' ? '카카오 계정' : 'Google 계정'

  return (
    <div className="flex flex-col min-h-full bg-white">
      {/* Header */}
      <header className="flex items-center justify-between h-14 px-4 bg-white border-b border-gray-100">
        <button
          onClick={() => navigate(-1)}
          className="text-[13px] font-bold text-primary-600 bg-mint-50 px-2.5 py-1 rounded-lg"
        >
          ← 내 거북이
        </button>
        <span className="text-[13px] font-bold text-gray-900">내 정보</span>
        <div className="w-16" />
      </header>

      <div className="flex-1 overflow-y-auto">
        {/* Profile */}
        <div className="py-6 text-center border-b border-gray-100">
          <button
            onClick={() => fileInputRef.current?.click()}
            className="relative w-[72px] h-[72px] rounded-full mx-auto mb-3 group"
          >
            {profileImage ? (
              <img src={profileImage} alt="프로필" className="w-full h-full rounded-full object-cover border-[3px] border-primary-500" />
            ) : (
              <div className="w-full h-full rounded-full bg-mint-50 border-[3px] border-primary-500 flex items-center justify-center">
                <TurtleIcon size={36} />
              </div>
            )}
            <div className="absolute bottom-0 right-0 w-6 h-6 bg-primary-500 rounded-full flex items-center justify-center shadow-sm">
              <Camera size={11} className="text-white" />
            </div>
          </button>
          <input ref={fileInputRef} type="file" accept="image/*" onChange={handleImageChange} className="hidden" />
          <p className="text-[18px] font-extrabold text-gray-900 mb-1">{userInfo?.nickname ?? '...'}</p>
          <p className="text-[12px] font-semibold text-gray-400">Lv.4 · 바다 수호자</p>
        </div>

        {/* 연결된 소셜 계정 */}
        <div className="px-5 py-4 border-b border-gray-100">
          <p className="text-[12px] font-bold text-gray-400 mb-2.5">연결된 소셜 계정</p>
          <div className="flex items-center gap-3 px-3.5 py-3 bg-gray-50 rounded-xl">
            <div className={`w-9 h-9 rounded-full flex items-center justify-center flex-shrink-0 ${
              userInfo?.socialProvider === 'kakao' ? 'bg-[#FEE500]' : 'bg-gray-200'
            }`}>
              {userInfo?.socialProvider === 'kakao' ? (
                <svg width="18" height="18" viewBox="0 0 24 24"><path d="M12 2C6.477 2 2 6.149 2 11.25c0 3.223 1.726 6.078 4.38 7.854v3.271l3.995-2.198A11.26 11.26 0 0012 20.5c5.523 0 10-4.149 10-9.25S17.523 2 12 2z" fill="#3A1D1D"/></svg>
              ) : (
                <span className="text-[13px] font-bold text-gray-600">G</span>
              )}
            </div>
            <div className="flex-1">
              <p className="text-[13px] font-bold text-gray-800">{socialLabel}</p>
              <p className="text-[11px] font-semibold text-gray-400">{userInfo?.socialEmail}</p>
            </div>
            <span className="text-[10px] font-bold text-primary-600 bg-mint-50 px-2 py-0.5 rounded-lg">연결됨</span>
          </div>
        </div>

        {/* 닉네임 변경 */}
        <div className="px-5 py-4 border-b border-gray-100">
          <p className="text-[12px] font-bold text-gray-400 mb-2.5">닉네임 변경</p>
          <div className="flex gap-2">
            <input
              type="text"
              value={nickname}
              onChange={(e) => { setNickname(e.target.value); setNicknameError(''); setNicknameEditing(true) }}
              maxLength={10}
              onFocus={(e) => e.target.style.borderColor = '#1D9E75'}
              onBlur={(e) => e.target.style.borderColor = 'rgba(0,0,0,0.08)'}
              className="flex-1 py-2.5 px-3.5 text-[14px] font-bold text-gray-900 bg-gray-50 rounded-xl border-[1.5px] border-gray-100 outline-none transition-colors"
              placeholder="닉네임"
            />
            <button
              onClick={handleNicknameSave}
              disabled={nicknameMutation.isPending}
              className="px-4 py-2.5 rounded-xl bg-primary-500 text-white text-[13px] font-bold hover:bg-primary-600 transition-colors whitespace-nowrap disabled:opacity-50"
            >
              저장
            </button>
          </div>
          {nicknameError ? (
            <p className="text-[10px] font-semibold text-red-400 mt-1.5">{nicknameError}</p>
          ) : (
            <p className="text-[10px] font-semibold text-gray-400 mt-1.5">2~10자, 특수문자 제외</p>
          )}
        </div>

        {/* 알림 설정 */}
        <div className="px-5 py-4 border-b border-gray-100">
          <p className="text-[12px] font-bold text-gray-400 mb-2.5">알림 설정</p>
          <div className="space-y-3">
            {[
              { key: 'raidStart' as const, label: '레이드 시작 알림', desc: '신청한 레이드가 시작될 때' },
              { key: 'pointsEarned' as const, label: '포인트 적립 알림', desc: '업로드·레이드 인증 완료 시' },
              { key: 'raidEnd' as const, label: '레이드 종료 알림', desc: '참여한 레이드가 종료될 때' },
            ].map(({ key, label, desc }) => (
              <div key={key} className="flex items-center justify-between">
                <div>
                  <p className="text-[13px] font-bold text-gray-800">{label}</p>
                  <p className="text-[10px] font-semibold text-gray-400">{desc}</p>
                </div>
                <Toggle
                  value={notifSettings[key]}
                  onChange={(v) => handleNotificationToggle(key, v)}
                  disabled={notifMutation.isPending || pushSyncing}
                />
              </div>
            ))}
          </div>
          {pushError && (
            <p className="text-[10px] font-semibold text-red-400 mt-2">{pushError}</p>
          )}
        </div>

        {/* 로그아웃 */}
        <div className="px-5 py-4 border-b border-gray-100">
          <button
            onClick={() => { storeLogout(); navigate(ROUTES.HOME, { replace: true }) }}
            className="w-full py-3 rounded-xl bg-gray-50 text-[14px] font-bold text-gray-500 border-[1.5px] border-gray-100 hover:bg-gray-100 transition-colors"
          >
            로그아웃
          </button>
        </div>

        {/* 회원 탈퇴 */}
        <div className="px-5 py-4 pb-8">
          <p className="text-[11px] font-semibold text-gray-400 mb-2.5">계정 관리</p>
          <button
            onClick={() => setShowDeleteModal(true)}
            className="w-full py-3 rounded-xl bg-transparent text-[13px] font-bold text-red-500 border-[1.5px] border-red-500 hover:bg-red-50 transition-colors"
          >
            회원 탈퇴
          </button>
        </div>
      </div>

      <DeleteModal
        open={showDeleteModal}
        onClose={() => setShowDeleteModal(false)}
        onConfirm={() => deleteMutation.mutate()}
        loading={deleteMutation.isPending}
      />
    </div>
  )
}
