import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { Camera, ChevronLeft } from 'lucide-react'
import { authApi } from '@/api/auth'
import { toMyTurtle } from '@/api/mappers/turtleMapper'
import { notificationApi } from '@/api/notification'
import { turtleApi } from '@/api/turtle'
import { userApi } from '@/api/user'
import TurtleIcon from '@/components/common/TurtleIcon'
import { EventToggleGroup } from '@/components/notification/EventToggleGroup'
import { WebPushToggle } from '@/components/notification/WebPushToggle'
import { FEATURES } from '@/config/features'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import type { AdminUserSearchResponse, UserProfileResponse, UserRole } from '@/types'
import type {
  NotificationPreferencePatchRequest,
  NotificationPreferenceResponse,
} from '@/types/notification'
import { registerPushSubscription, unregisterPushSubscription } from '@/utils/pushSubscription'
import backgroundPng from '@/assets/background.png'

const ALL_USER_ROLES: UserRole[] = ['USER', 'ADMIN', 'SUPER_ADMIN']
const ROLE_LABELS: Record<UserRole, string> = {
  USER: '일반 사용자',
  ADMIN: '관리자',
  SUPER_ADMIN: '슈퍼관리자',
}

type NicknameCheckStatus = 'idle' | 'checking' | 'available' | 'duplicated' | 'error'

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
              <h3 className="mb-2 text-[17px] font-extrabold text-slate-900">계정을 삭제하시겠어요?</h3>
              <p className="mb-6 text-[13px] font-medium leading-relaxed text-slate-500">
                계정을 삭제하면 활동 기록과 정보가 함께 사라집니다.
                <br />
                삭제된 계정은 다시 복구할 수 없어요.
              </p>
              <div className="flex gap-3">
                <button onClick={onClose} className="flex-1 rounded-2xl bg-slate-100 py-3 text-[14px] font-bold text-slate-600">
                  취소
                </button>
                <button onClick={onConfirm} disabled={loading} className="flex-1 rounded-2xl bg-red-500 py-3 text-[14px] font-bold text-white">
                  {loading ? '삭제 중...' : '삭제하기'}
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
  const { user, setUser, logout } = useAuthStore()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [profileImage, setProfileImage] = useState<string | null>(null)
  const [nickname, setNickname] = useState('')
  const [nicknameEditing, setNicknameEditing] = useState(false)
  const [nicknameError, setNicknameError] = useState('')
  const [nicknameCheckStatus, setNicknameCheckStatus] = useState<NicknameCheckStatus>('idle')
  const [pushError, setPushError] = useState('')
  const [pushSyncing, setPushSyncing] = useState(false)
  const [showDeleteModal, setShowDeleteModal] = useState(false)
  const [searchEmail, setSearchEmail] = useState('')
  const [searchError, setSearchError] = useState('')
  const [roleUpdateMessage, setRoleUpdateMessage] = useState('')
  const [searchedUser, setSearchedUser] = useState<AdminUserSearchResponse | null>(null)
  const [selectedRole, setSelectedRole] = useState<UserRole | ''>('')
  const [profileImageError, setProfileImageError] = useState('')

  const { data: userInfo } = useQuery<UserProfileResponse>({
    queryKey: ['user', 'me'],
    queryFn: () => userApi.getMe().then((r) => r.data),
  })

  useEffect(() => {
    setProfileImage(user?.profileImage ?? null)
  }, [user?.profileImage])

  const preferenceQuery = useQuery({
    queryKey: ['notification-preferences'],
    queryFn: notificationApi.getPreference,
  })
  const turtleQuery = useQuery({
    queryKey: ['turtles', 'me'],
    queryFn: () => turtleApi.getMyTurtle().then((r) => toMyTurtle(r.data)),
    enabled: !!user,
  })

  useEffect(() => {
    if (!userInfo) return
    if (!nicknameEditing) setNickname(userInfo.nickname ?? '')

    setUser({
      userId: userInfo.id,
      nickname: userInfo.nickname ?? '',
      profileImage: userInfo.profileImageUrl ?? user?.profileImage ?? null,
      socialProvider: user?.socialProvider,
      socialEmail: userInfo.email ?? user?.socialEmail ?? '',
      createdAt: userInfo.createdAt,
      id: userInfo.id,
      accountState: userInfo.accountState,
      role: userInfo.role ?? null,
      guestId: userInfo.guestId ?? null,
      promotedAt: userInfo.promotedAt ?? null,
      anonymizedAt: userInfo.anonymizedAt ?? null,
      lastActiveAt: userInfo.lastActiveAt ?? null,
      email: userInfo.email ?? null,
    })
  }, [nicknameEditing, setUser, user?.socialEmail, user?.socialProvider, userInfo])

  const currentNickname = userInfo?.nickname ?? user?.nickname ?? ''
  const trimmedNickname = nickname.trim()
  const isNicknameValid = trimmedNickname.length >= 2
    && trimmedNickname.length <= 10
    && !/[^가-힣a-zA-Z0-9]/.test(trimmedNickname)
  const isNicknameChanged = trimmedNickname !== currentNickname.trim()

  useEffect(() => {
    if (!nicknameEditing || !isNicknameValid) {
      setNicknameCheckStatus('idle')
      return
    }
    if (!isNicknameChanged) {
      setNicknameCheckStatus('available')
      setNicknameError('')
      return
    }

    let cancelled = false
    const timer = window.setTimeout(() => {
      setNicknameCheckStatus('checking')
      userApi.checkNickname(trimmedNickname)
        .then((res) => {
          if (cancelled) return
          setNicknameCheckStatus(res.data.available ? 'available' : 'duplicated')
          setNicknameError(res.data.available ? '' : '이미 사용 중인 닉네임입니다.')
        })
        .catch(() => {
          if (cancelled) return
          setNicknameCheckStatus('error')
          setNicknameError('닉네임 확인에 실패했습니다. 다시 시도해주세요.')
        })
    }, 400)

    return () => {
      cancelled = true
      window.clearTimeout(timer)
    }
  }, [isNicknameChanged, isNicknameValid, nicknameEditing, trimmedNickname])

  const nicknameMutation = useMutation({
    mutationFn: (name: string) => userApi.updateProfile({ nickname: name }),
    onSuccess: (res) => {
      if (user) setUser({ ...user, nickname: res.data.nickname, profileImage: res.data.profileImageUrl ?? user.profileImage ?? null })
      setNickname(res.data.nickname)
      setNicknameEditing(false)
      setNicknameError('')
      void queryClient.invalidateQueries({ queryKey: ['user', 'me'] })
    },
    onError: (err: unknown) => {
      const code = (err as { response?: { data?: { code?: string } } })?.response?.data?.code
      if (code === 'NICKNAME_DUPLICATED') setNicknameError('이미 사용 중인 닉네임입니다.')
      else setNicknameError('닉네임을 저장하지 못했습니다.')
    },
  })

  const preferencePatchMutation = useMutation({
    mutationFn: (patch: NotificationPreferencePatchRequest) => notificationApi.patchPreference(patch),
    onSuccess: (data) => {
      queryClient.setQueryData<NotificationPreferenceResponse>(['notification-preferences'], data)
    },
  })

  const profileImageMutation = useMutation({
    mutationFn: (nextImage: string | null) => userApi.updateProfile({ profileImageUrl: nextImage }),
    onSuccess: (res) => {
      if (user) {
        setUser({ ...user, profileImage: res.data.profileImageUrl ?? null })
      }
      setProfileImage(res.data.profileImageUrl ?? null)
      setProfileImageError('')
      void queryClient.invalidateQueries({ queryKey: ['user', 'me'] })
      void queryClient.invalidateQueries({ queryKey: ['rankings', 'cumulative'] })
    },
    onError: () => {
      setProfileImageError('프로필 사진을 저장하지 못했어요.')
    },
  })

  const userSearchMutation = useMutation({
    mutationFn: (email: string) => userApi.searchUserByEmail(email).then((r) => r.data),
    onSuccess: (data) => {
      setSearchError('')
      setRoleUpdateMessage('')
      setSearchedUser(data)
      setSelectedRole(data.availableRoles[0] ?? '')
    },
    onError: () => {
      setSearchedUser(null)
      setSelectedRole('')
      setRoleUpdateMessage('')
      setSearchError('사용자를 찾지 못했어요. 이메일을 다시 확인해 주세요.')
    },
  })

  const roleChangeMutation = useMutation({
    mutationFn: ({ userId, newRole }: { userId: string; newRole: UserRole }) =>
      userApi.changeUserRole(userId, newRole).then((r) => r.data),
    onSuccess: (data) => {
      const nextCurrentRole = data.newRole
      setSearchError('')
      setRoleUpdateMessage(`권한을 ${ROLE_LABELS[nextCurrentRole]}로 변경했어요.`)
      setSearchedUser((prev) => prev ? {
        ...prev,
        currentRole: nextCurrentRole,
        availableRoles: ALL_USER_ROLES.filter((role) => role !== nextCurrentRole),
      } : prev)
      setSelectedRole(ALL_USER_ROLES.find((role) => role !== nextCurrentRole) ?? '')
      if (user?.id === data.id || user?.userId === data.id) {
        setUser({
          ...user,
          role: nextCurrentRole,
        })
      }
      void queryClient.invalidateQueries({ queryKey: ['user', 'me'] })
    },
    onError: () => {
      setRoleUpdateMessage('')
      setSearchError('권한을 변경하지 못했어요. 잠시 후 다시 시도해 주세요.')
    },
  })

  async function performLogout() {
    try {
      await authApi.logout()
    } catch {
      // Ignore server logout failure and clear local session anyway.
    }
    logout()
  }

  const deleteMutation = useMutation({
    mutationFn: () => userApi.deleteAccount(),
    onSuccess: () => {
      logout()
      navigate(ROUTES.LOGIN, { replace: true })
    },
  })

  async function handleNicknameSave() {
    if (nickname.length < 2 || nickname.length > 10) {
      setNicknameError('닉네임은 2자 이상 10자 이하로 입력해주세요.')
      return
    }
    if (/[^가-힣a-zA-Z0-9]/.test(nickname)) {
      setNicknameError('닉네임은 한글, 영문, 숫자만 사용할 수 있어요.')
      return
    }
    if (!isNicknameChanged) {
      setNickname(currentNickname)
      setNicknameEditing(false)
      setNicknameError('')
      setNicknameCheckStatus('idle')
      return
    }

    try {
      const nicknameCheck = await userApi.checkNickname(trimmedNickname)
      if (!nicknameCheck.data.available) {
        setNicknameCheckStatus('duplicated')
        setNicknameError('이미 사용 중인 닉네임입니다.')
        return
      }
    } catch {
      setNicknameCheckStatus('error')
      setNicknameError('닉네임 확인에 실패했습니다. 다시 시도해주세요.')
      return
    }

    nicknameMutation.mutate(trimmedNickname)
  }

  function handleImageChange(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file || file.size > 5 * 1024 * 1024) return
    const reader = new FileReader()
    reader.onload = (ev) => {
      const nextImage = ev.target?.result as string
      setProfileImage(nextImage)
      setProfileImageError('')
      profileImageMutation.mutate(nextImage)
    }
    reader.readAsDataURL(file)
  }

  function handleEventPreferencePatch(patch: NotificationPreferencePatchRequest) {
    setPushError('')
    preferencePatchMutation.mutate(patch)
  }

  function getErrorCode(err: unknown): string | undefined {
    return (err as { code?: string })?.code
      ?? (err as { message?: string })?.message
  }

  function getErrorName(err: unknown): string | undefined {
    return (err as { name?: string })?.name
  }

  function getHttpStatus(err: unknown): number | undefined {
    return (err as { status?: number })?.status
      ?? (err as { response?: { status?: number } })?.response?.status
  }

  async function handleWebPushToggle(nextValue: boolean) {
    if (!FEATURES.webPush) return

    setPushError('')
    setPushSyncing(true)
    let registered = false
    try {
      if (nextValue) {
        await registerPushSubscription()
        registered = true
      } else {
        await unregisterPushSubscription()
      }

      try {
        const updated = await preferencePatchMutation.mutateAsync({ webPushEnabled: nextValue })
        queryClient.setQueryData<NotificationPreferenceResponse>(['notification-preferences'], updated)
      } catch {
        setPushError(
          registered
            ? '푸시는 등록됐지만 알림 설정 동기화에 실패했습니다. 다시 시도해 주세요.'
            : '푸시는 해제됐지만 알림 설정 동기화에 실패했습니다. 다시 시도해 주세요.',
        )
      }
    } catch (err: unknown) {
      console.error('[WebPush] Failed to change web push setting', err)
      const code = getErrorCode(err)
      const name = getErrorName(err)
      const status = getHttpStatus(err)
      if (code === 'NOTIFICATION_PERMISSION_DENIED') setPushError('브라우저 알림 권한이 거부되어 푸시를 켤 수 없어요.')
      else if (code === 'VAPID_KEY_NOT_SET') setPushError('푸시 알림 설정이 아직 준비되지 않았어요.')
      else if (code === 'NOTIFICATION_NOT_SUPPORTED') setPushError('현재 브라우저에서는 알림 기능을 지원하지 않아요.')
      else if (code === 'PUSH_NOT_SUPPORTED' || code === 'SERVICE_WORKER_NOT_SUPPORTED') setPushError('현재 브라우저에서는 웹 푸시를 지원하지 않아요.')
      else if (code === 'PUSH_FEATURE_DISABLED') setPushError('푸시 기능이 현재 비활성화되어 있어요.')
      else if (code === 'PUSH_SUBSCRIPTION_ID_EMPTY') setPushError('푸시 등록 응답이 올바르지 않아요. 잠시 후 다시 시도해 주세요.')
      else if (code === 'INVALID_PUSH_SUBSCRIPTION') setPushError('브라우저 푸시 구독 정보가 올바르지 않아요. 사이트 데이터를 삭제한 뒤 다시 시도해 주세요.')
      else if (name === 'AbortError') setPushError('브라우저 Push Service 등록에 실패했습니다. 브라우저 프로필 또는 push service 상태를 확인해 주세요.')
      else if (name === 'InvalidAccessError') setPushError('브라우저가 VAPID 공개키를 거부했습니다. 푸시 키 설정을 확인해 주세요.')
      else if (name === 'NotAllowedError' || name === 'SecurityError') setPushError('브라우저 알림 권한 또는 보안 설정 때문에 푸시를 켤 수 없어요.')
      else if (status === 404) setPushError('푸시 구독 정보를 서버에서 찾을 수 없어요. 다시 시도해 주세요.')
      else setPushError('웹 푸시 설정을 변경하지 못했습니다.')
    } finally {
      setPushSyncing(false)
    }
  }

  const preference = preferenceQuery.data
  const turtle = turtleQuery.data
  const expPercent = turtle && turtle.nextLevelExp > 0
    ? Math.min((turtle.currentExp / turtle.nextLevelExp) * 100, 100)
    : 0
  const provider = user?.socialProvider
  const socialLabel = provider === 'kakao' ? '카카오 계정' : provider === 'google' ? 'Google 계정' : '연결된 계정'
  const socialEmail = userInfo?.email ?? user?.socialEmail ?? ''
  const notificationDisabled = preferencePatchMutation.isPending || pushSyncing || preferenceQuery.isLoading
  const effectiveRole = userInfo?.role ?? user?.role ?? null
  const isSuperAdmin = effectiveRole === 'SUPER_ADMIN'

  function handleUserSearch() {
    const trimmedEmail = searchEmail.trim()
    if (!trimmedEmail) {
      setSearchError('이메일을 입력해 주세요.')
      return
    }
    userSearchMutation.mutate(trimmedEmail)
  }

  function handleRoleChange() {
    if (!searchedUser || !selectedRole) {
      setSearchError('변경할 권한을 선택해 주세요.')
      return
    }
    roleChangeMutation.mutate({ userId: searchedUser.id, newRole: selectedRole })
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

      <header className="relative z-10 flex h-14 items-center px-4">
        <button
          onClick={() => navigate(-1)}
          className="inline-flex items-center gap-1 rounded-full border border-white/45 bg-white/70 px-3 py-1.5 text-[12px] font-bold text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)] backdrop-blur-lg"
        >
          <ChevronLeft size={14} />
          뒤로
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
                  <TurtleIcon level={turtle?.level ?? 1} size={42} />
                </div>
              )}
              <div className="absolute bottom-0 right-0 flex h-7 w-7 items-center justify-center rounded-full bg-gradient-to-r from-emerald-500 to-sky-500 shadow-[0_8px_18px_rgba(16,185,129,0.2)]">
                <Camera size={12} className="text-white" />
              </div>
            </button>
            <input ref={fileInputRef} type="file" accept="image/*" onChange={handleImageChange} className="hidden" />
            {profileImageError && (
              <p className="mt-2 text-[11px] font-semibold text-red-400">{profileImageError}</p>
            )}

            <p className="text-[24px] font-black tracking-[-0.03em] text-slate-900">{userInfo?.nickname ?? '...'}</p>
            {turtle && (
              <div className="mx-auto mt-3 max-w-[240px] rounded-[22px] border border-white/45 bg-white/70 px-4 py-3 text-left shadow-[0_14px_30px_rgba(15,23,42,0.06)]">
                <div className="mb-2 flex items-center justify-between gap-2">
                  <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700">
                    Lv.{turtle.level}
                  </span>
                  <span className="rounded-full bg-sky-50 px-2.5 py-1 text-[10px] font-bold text-sky-700">
                    {turtle.stageName}
                  </span>
                </div>
                <div className="mb-1 h-[7px] overflow-hidden rounded-full bg-slate-200/80">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 transition-all duration-500"
                    style={{ width: `${expPercent}%` }}
                  />
                </div>
                <div className="flex items-center justify-between text-[10px] font-bold text-slate-500">
                  <span>{turtle.currentExp.toLocaleString()} / {turtle.nextLevelExp.toLocaleString()} EXP</span>
                  <span>총 {turtle.totalPoints.toLocaleString()}P</span>
                </div>
              </div>
            )}
            <p className="mt-1 text-[12px] font-semibold text-slate-500">{socialLabel}</p>
          </div>
        </section>

        <div className="mt-4 space-y-4">
          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-sky-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-sky-700 shadow-[0_8px_18px_rgba(56,189,248,0.08)]">
                연결 계정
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
                <p className="truncate text-[11px] font-semibold text-slate-400">{socialEmail || '이메일 정보가 없습니다.'}</p>
              </div>
              <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[10px] font-bold text-emerald-700">연결됨</span>
            </div>
          </section>

          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-emerald-200/70 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-emerald-700 shadow-[0_8px_18px_rgba(16,185,129,0.08)]">
                닉네임 설정
              </h3>
            </div>
            <div className="flex gap-2">
              <input
                type="text"
                value={nickname}
                onChange={(e) => {
                  setNickname(e.target.value)
                  setNicknameError('')
                  setNicknameCheckStatus('idle')
                  setNicknameEditing(true)
                }}
                maxLength={10}
                className="flex-1 rounded-2xl border border-white/45 bg-white/75 px-3.5 py-3 text-[14px] font-bold text-slate-900 outline-none transition-colors focus:border-emerald-300"
                placeholder="닉네임을 입력해주세요"
              />
              <button
                onClick={handleNicknameSave}
                disabled={nicknameMutation.isPending || !isNicknameValid || (isNicknameChanged && nicknameCheckStatus !== 'available')}
                className="whitespace-nowrap rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 px-4 py-3 text-[13px] font-bold text-white shadow-[0_12px_28px_rgba(16,185,129,0.2)] disabled:opacity-50"
              >
                저장
              </button>
            </div>
            {nicknameError ? (
              <p className="mt-1.5 text-[10px] font-semibold text-red-400">{nicknameError}</p>
            ) : (
              <p className="mt-1.5 text-[10px] font-semibold text-slate-400">2~10자, 한글/영문/숫자만 사용할 수 있어요.</p>
            )}
          </section>

          <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
            <div className="mb-3 flex items-center justify-between px-1">
              <h3 className="inline-flex items-center rounded-full border border-slate-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-slate-700 shadow-[0_8px_18px_rgba(15,23,42,0.06)]">
                알림 설정
              </h3>
            </div>
            {preference ? (
              <div className="space-y-3">
                <EventToggleGroup
                  preference={preference}
                  disabled={notificationDisabled}
                  onPatch={handleEventPreferencePatch}
                />
                <WebPushToggle
                  checked={preference.webPushEnabled}
                  disabled={notificationDisabled}
                  available={FEATURES.webPush}
                  error={pushError}
                  onChange={(value) => {
                    void handleWebPushToggle(value)
                  }}
                />
              </div>
            ) : (
              <p className="py-4 text-center text-[12px] font-medium text-slate-400">
                {preferenceQuery.isError ? '알림 설정을 불러오지 못했습니다.' : '알림 설정을 불러오는 중입니다.'}
              </p>
            )}
          </section>

          {isSuperAdmin && (
            <section className="rounded-[26px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-lg">
              <div className="mb-3 flex items-center justify-between px-1">
                <h3 className="inline-flex items-center rounded-full border border-violet-200/80 bg-white/72 px-3 py-1 text-[12px] font-extrabold text-violet-700 shadow-[0_8px_18px_rgba(124,58,237,0.08)]">
                  사용자 권한 관리
                </h3>
              </div>

              <div className="space-y-3">
                <div className="flex gap-2">
                  <input
                    type="email"
                    value={searchEmail}
                    onChange={(e) => {
                      setSearchEmail(e.target.value)
                      setSearchError('')
                      setRoleUpdateMessage('')
                    }}
                    placeholder="권한을 변경할 사용자 이메일"
                    className="flex-1 rounded-2xl border border-white/45 bg-white/75 px-3.5 py-3 text-[13px] font-semibold text-slate-900 outline-none transition-colors focus:border-violet-300"
                  />
                  <button
                    type="button"
                    onClick={handleUserSearch}
                    disabled={userSearchMutation.isPending}
                    className="whitespace-nowrap rounded-2xl bg-slate-900 px-4 py-3 text-[13px] font-bold text-white disabled:opacity-50"
                  >
                    검색
                  </button>
                </div>

                {searchedUser && (
                  <div className="rounded-[22px] border border-violet-100 bg-white/78 p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="truncate text-[13px] font-bold text-slate-900">{searchedUser.email}</p>
                        <p className="mt-1 text-[11px] font-semibold text-slate-500">
                          현재 권한: {ROLE_LABELS[searchedUser.currentRole]}
                        </p>
                      </div>
                      <span className="rounded-full bg-violet-50 px-2.5 py-1 text-[10px] font-bold text-violet-700">
                        {ROLE_LABELS[searchedUser.currentRole]}
                      </span>
                    </div>

                    <div className="mt-3 flex gap-2">
                      <select
                        value={selectedRole}
                        onChange={(e) => setSelectedRole(e.target.value as UserRole)}
                        className="flex-1 rounded-2xl border border-white/45 bg-white px-3.5 py-3 text-[13px] font-semibold text-slate-900 outline-none transition-colors focus:border-violet-300"
                      >
                        <option value="" disabled>변경할 권한 선택</option>
                        {searchedUser.availableRoles.map((role) => (
                          <option key={role} value={role}>{ROLE_LABELS[role]}</option>
                        ))}
                      </select>
                      <button
                        type="button"
                        onClick={handleRoleChange}
                        disabled={!selectedRole || roleChangeMutation.isPending}
                        className="whitespace-nowrap rounded-2xl bg-gradient-to-r from-violet-500 to-fuchsia-500 px-4 py-3 text-[13px] font-bold text-white disabled:opacity-50"
                      >
                        권한 변경
                      </button>
                    </div>
                  </div>
                )}

                {searchError ? (
                  <p className="text-[11px] font-semibold text-red-400">{searchError}</p>
                ) : roleUpdateMessage ? (
                  <p className="text-[11px] font-semibold text-emerald-600">{roleUpdateMessage}</p>
                ) : (
                  <p className="text-[11px] font-semibold text-slate-400">
                    슈퍼관리자는 등록된 사용자의 권한을 이메일로 검색해 변경할 수 있어요.
                  </p>
                )}
              </div>
            </section>
          )}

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
                계정 삭제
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
