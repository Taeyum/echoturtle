import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { Camera, ChevronLeft } from 'lucide-react'
import { authApi } from '@/api/auth'
import { userApi } from '@/api/user'
import TurtleIcon from '@/components/common/TurtleIcon'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import type { NotificationSettings, UserProfileResponse } from '@/types'
import { registerPushSubscription, unregisterPushSubscription } from '@/utils/pushSubscription'
import backgroundPng from '@/assets/background.png'

type MyInfoUser = UserProfileResponse & { notificationSettings: NotificationSettings }

const NOTIFICATION_SETTINGS_KEY = 'myinfo_notification_settings'
const DEFAULT_NOTIFICATION_SETTINGS: NotificationSettings = {
  raidStart: true,
  pointsEarned: true,
  raidEnd: false,
}

function loadNotificationSettings(): NotificationSettings {
  if (typeof window === 'undefined') return DEFAULT_NOTIFICATION_SETTINGS

  try {
    const raw = window.localStorage.getItem(NOTIFICATION_SETTINGS_KEY)
    if (!raw) return DEFAULT_NOTIFICATION_SETTINGS
    return { ...DEFAULT_NOTIFICATION_SETTINGS, ...(JSON.parse(raw) as Partial<NotificationSettings>) }
  } catch {
    return DEFAULT_NOTIFICATION_SETTINGS
  }
}

function saveNotificationSettings(settings: NotificationSettings) {
  if (typeof window === 'undefined') return
  window.localStorage.setItem(NOTIFICATION_SETTINGS_KEY, JSON.stringify(settings))
}

function Toggle({
  value,
  onChange,
  disabled = false,
}: {
  value: boolean
  onChange: (v: boolean) => void
  disabled?: boolean
}) {
  return (
    <button
      onClick={() => onChange(!value)}
      disabled={disabled}
      className="relative h-6 w-11 flex-shrink-0 rounded-full transition-colors duration-200"
      style={{ background: value ? '#14b8a6' : 'rgba(148,163,184,0.28)' }}
    >
      <motion.div
        className="absolute top-[3px] h-[18px] w-[18px] rounded-full bg-white shadow-sm"
        animate={{ left: value ? 21 : 3 }}
        transition={{ type: 'spring', stiffness: 500, damping: 30 }}
      />
    </button>
  )
}

function DeleteModal({
  open,
  onClose,
  onConfirm,
  loading,
}: {
  open: boolean
  onClose: () => void
  onConfirm: () => void
  loading: boolean
}) {
  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 bg-black/40"
            onClick={onClose}
          />
          <div className="fixed inset-0 z-50 flex items-center justify-center px-5">
            <motion.div
              initial={{ opacity: 0, scale: 0.95, y: 20 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.95, y: 20 }}
              className="w-full max-w-[340px] rounded-[28px] border border-white/45 bg-white/88 p-6 shadow-[0_30px_80px_rgba(15,23,42,0.18)] backdrop-blur-xl"
            >
              <h3 className="mb-2 text-[17px] font-extrabold text-slate-900">정말 탈퇴하시겠어요?</h3>
              <p className="mb-6 text-[13px] font-medium leading-relaxed text-slate-500">
                탈퇴하면 거북이, 포인트, 뱃지 등
                <br />
                모든 데이터가 삭제되며 복구할 수 없어요.
              </p>
              <div className="flex gap-3">
                <button onClick={onClose} className="flex-1 rounded-2xl bg-slate-100 py-3 text-[14px] font-bold text-slate-600">
                  취소
                </button>
                <button onClick={onConfirm} disabled={loading} className="flex-1 rounded-2xl bg-red-500 py-3 text-[14px] font-bold text-white">
                  {loading ? '처리 중...' : '탈퇴하기'}
                </button>
              </div>
            </motion.div>
          </div>
        </>
      )}
    </AnimatePresence>
  )
}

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
      const data = (await userApi.getMe()).data
      return {
        ...data,
        notificationSettings: loadNotificationSettings(),
      }
    },
    select: (data) => {
      if (!nicknameEditing && nickname === '') setNickname(data.nickname ?? '')
      return data
    },
  })

  const nicknameMutation = useMutation({
    mutationFn: (name: string) => userApi.updateProfile({ nickname: name }),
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

  const notifSettings = userInfo?.notificationSettings ?? DEFAULT_NOTIFICATION_SETTINGS

  const notifMutation = useMutation({
    mutationFn: (settings: Partial<NotificationSettings>) => userApi.updateNotifications(settings),
    onSuccess: (_, settings) => {
      const nextSettings = { ...notifSettings, ...settings }
      saveNotificationSettings(nextSettings)
      queryClient.setQueryData<MyInfoUser>(['user', 'me'], (prev) =>
        prev ? { ...prev, notificationSettings: nextSettings } : prev,
      )
    },
  })

  async function performLogout() {
    const rt = useAuthStore.getState().refreshToken
    if (rt) {
      try {
        await authApi.logout(rt)
      } catch {
        // Ignore server logout failure and clear local session anyway.
      }
    }
    storeLogout()
  }

  const deleteMutation = useMutation({
    mutationFn: () => userApi.deleteAccount(),
    onSuccess: () => {
      storeLogout()
      navigate(ROUTES.LOGIN, { replace: true })
    },
  })

  function handleNicknameSave() {
    if (nickname.length < 2 || nickname.length > 10) {
      setNicknameError('2~10자로 입력해주세요')
      return
    }
    if (/[^가-힣a-zA-Z0-9]/.test(nickname)) {
      setNicknameError('특수문자는 사용할 수 없어요')
      return
    }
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

  const provider = user?.socialProvider
  const socialLabel = provider === 'kakao' ? '카카오 계정' : provider === 'google' ? 'Google 계정' : '연결된 계정'
  const socialEmail = userInfo?.email ?? user?.socialEmail ?? ''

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

      <header className="relative z-10 flex h-14 items-center px-4">
        <button
          onClick={() => navigate(-1)}
          className="inline-flex items-center gap-1 rounded-full border border-white/45 bg-white/70 px-3 py-1.5 text-[12px] font-bold text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <ChevronLeft size={14} />
          내 거북이
        </button>
      </header>

      <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-24 pt-1">
        <section className="relative overflow-hidden rounded-[30px] border border-white/45 bg-white/58 p-5 shadow-[0_24px_60px_rgba(15,23,42,0.08)] backdrop-blur-xl">
          <div className="absolute inset-0 bg-[linear-gradient(135deg,rgba(255,255,255,0.24),rgba(110,231,183,0.08),rgba(125,211,252,0.16))]" />
          <div className="relative text-center">
            <button onClick={() => fileInputRef.current?.click()} className="relative mx-auto mb-3 block h-[84px] w-[84px] rounded-full">
              {profileImage ? (
                <img src={profileImage} alt="프로필" className="h-full w-full rounded-full border-[3px] border-emerald-400 object-cover" />
              ) : (
                <div className="flex h-full w-full items-center justify-center rounded-full border-[3px] border-emerald-400 bg-white/72">
                  <TurtleIcon size={42} />
                </div>
              )}
              <div className="absolute bottom-0 right-0 flex h-7 w-7 items-center justify-center rounded-full bg-gradient-to-r from-emerald-500 to-sky-500 shadow-[0_8px_18px_rgba(16,185,129,0.2)]">
                <Camera size={12} className="text-white" />
              </div>
            </button>
            <input ref={fileInputRef} type="file" accept="image/*" onChange={handleImageChange} className="hidden" />

            <p className="text-[24px] font-black tracking-[-0.03em] text-slate-900">{userInfo?.nickname ?? '...'}</p>
            <p className="mt-1 text-[12px] font-semibold text-slate-500">{socialLabel}</p>
          </div>
        </section>

        <div className="mt-4 space-y-4">
          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-sky-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-sky-700 shadow-[0_8px_18px_rgba(56,189,248,0.08)]">
                연결된 계정
              </h3>
            </div>
            <div className="flex items-center gap-3 rounded-[22px] bg-white/72 px-3.5 py-3">
              <div className={`flex h-10 w-10 items-center justify-center rounded-full ${provider === 'kakao' ? 'bg-[#FEE500]' : 'bg-slate-200'}`}>
                {provider === 'kakao' ? (
                  <svg width="18" height="18" viewBox="0 0 24 24"><path d="M12 2C6.477 2 2 6.149 2 11.25c0 3.223 1.726 6.078 4.38 7.854v3.271l3.995-2.198A11.26 11.26 0 0012 20.5c5.523 0 10-4.149 10-9.25S17.523 2 12 2z" fill="#3A1D1D"/></svg>
                ) : (
                  <span className="text-[13px] font-bold text-slate-600">G</span>
                )}
              </div>
              <div className="min-w-0 flex-1">
                <p className="text-[13px] font-bold text-slate-800">{socialLabel}</p>
                <p className="truncate text-[11px] font-semibold text-slate-400">{socialEmail || '이메일 정보 없음'}</p>
              </div>
              <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700">연결됨</span>
            </div>
          </section>

          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)]">
                닉네임 변경
              </h3>
            </div>
            <div className="flex gap-2">
              <input
                type="text"
                value={nickname}
                onChange={(e) => {
                  setNickname(e.target.value)
                  setNicknameError('')
                  setNicknameEditing(true)
                }}
                maxLength={10}
                className="flex-1 rounded-2xl border border-white/45 bg-white/75 px-3.5 py-3 text-[14px] font-bold text-slate-900 outline-none transition-colors focus:border-emerald-300"
                placeholder="닉네임"
              />
              <button
                onClick={handleNicknameSave}
                disabled={nicknameMutation.isPending}
                className="whitespace-nowrap rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 px-4 py-3 text-[13px] font-bold text-white shadow-[0_12px_28px_rgba(16,185,129,0.2)] disabled:opacity-50"
              >
                저장
              </button>
            </div>
            {nicknameError ? (
              <p className="mt-1.5 text-[10px] font-semibold text-red-400">{nicknameError}</p>
            ) : (
              <p className="mt-1.5 text-[10px] font-semibold text-slate-400">2~10자, 특수문자 제외</p>
            )}
          </section>

          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-slate-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-slate-700 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
                알림 설정
              </h3>
            </div>
            <div className="space-y-3">
              {[
                { key: 'raidStart' as const, label: '클린업 시작 알림', desc: '신청한 클린업이 시작될 때' },
                { key: 'pointsEarned' as const, label: '포인트 적립 알림', desc: '업로드·인증 완료 시' },
                { key: 'raidEnd' as const, label: '클린업 종료 알림', desc: '참여한 클린업이 종료될 때' },
              ].map(({ key, label, desc }) => (
                <div key={key} className="flex items-center justify-between rounded-[20px] bg-white/72 px-3.5 py-3">
                  <div>
                    <p className="text-[13px] font-bold text-slate-800">{label}</p>
                    <p className="text-[10px] font-semibold text-slate-400">{desc}</p>
                  </div>
                  <Toggle
                    value={notifSettings[key]}
                    onChange={(v) => handleNotificationToggle(key, v)}
                    disabled={notifMutation.isPending || pushSyncing}
                  />
                </div>
              ))}
            </div>
            {pushError && <p className="mt-2 text-[10px] font-semibold text-red-400">{pushError}</p>}
          </section>

          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="grid gap-3">
              <button
                onClick={() => {
                  void performLogout().then(() => navigate(ROUTES.HOME, { replace: true }))
                }}
                className="w-full rounded-2xl border border-white/45 bg-white/72 py-3 text-[14px] font-bold text-slate-600"
              >
                로그아웃
              </button>
              <button
                onClick={() => setShowDeleteModal(true)}
                className="w-full rounded-2xl border border-red-200 bg-red-50/80 py-3 text-[13px] font-bold text-red-500"
              >
                회원 탈퇴
              </button>
            </div>
          </section>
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
