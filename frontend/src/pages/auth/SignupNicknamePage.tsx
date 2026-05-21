import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { motion } from 'framer-motion'
import { Camera } from 'lucide-react'
import { ROUTES } from '@/constants/routes'
import TurtleIcon from '@/components/common/TurtleIcon'
import { userApi } from '@/api/user'
import { useAuthStore } from '@/stores/useAuthStore'

const fadeUp = {
  hidden: { opacity: 0, y: 30, filter: 'blur(6px)' },
  visible: (i: number) => ({
    opacity: 1,
    y: 0,
    filter: 'blur(0px)',
    transition: { delay: i * 0.12 + 0.2, duration: 0.6, ease: [0.25, 0.46, 0.45, 0.94] as const },
  }),
}

type NicknameCheckStatus = 'idle' | 'checking' | 'available' | 'duplicated' | 'error'

export default function SignupNicknamePage() {
  const navigate = useNavigate()
  const { user, setUser, setSignupStatus } = useAuthStore()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [nickname, setNickname] = useState('')
  const [profileImage, setProfileImage] = useState<string | null>(user?.profileImage ?? null)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [nicknameCheckStatus, setNicknameCheckStatus] = useState<NicknameCheckStatus>('idle')

  const isValid = nickname.length >= 2 && nickname.length <= 10 && !/[^가-힣a-zA-Z0-9]/.test(nickname)
  const charCount = nickname.length
  const canSubmit = isValid && nicknameCheckStatus === 'available' && !isSubmitting

  useEffect(() => {
    if (!isValid) {
      setNicknameCheckStatus('idle')
      return
    }

    let cancelled = false
    const timer = window.setTimeout(() => {
      setNicknameCheckStatus('checking')
      userApi.checkNickname(nickname)
        .then((res) => {
          if (cancelled) return
          setNicknameCheckStatus(res.data.available ? 'available' : 'duplicated')
          setError(res.data.available ? '' : '이미 사용 중인 닉네임이에요')
        })
        .catch(() => {
          if (cancelled) return
          setNicknameCheckStatus('error')
          setError('닉네임 확인에 실패했어요. 다시 시도해주세요')
        })
    }, 400)

    return () => {
      cancelled = true
      window.clearTimeout(timer)
    }
  }, [isValid, nickname])

  function handleNicknameChange(value: string) {
    setNickname(value)
    setError('')
    setNicknameCheckStatus('idle')

    if (value.length > 0 && value.length < 2) {
      setError('2자 이상 입력해주세요')
    } else if (value.length > 10) {
      setError('10자 이하로 입력해주세요')
    } else if (/[^가-힣a-zA-Z0-9]/.test(value)) {
      setError('특수문자는 사용할 수 없어요')
    }
  }

  function handleImageClick() {
    fileInputRef.current?.click()
  }

  function handleImageChange(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return

    if (file.size > 5 * 1024 * 1024) {
      setError('이미지는 5MB 이하로 올려주세요')
      return
    }

    const reader = new FileReader()
    reader.onload = (ev) => {
      const nextImage = ev.target?.result as string
      setProfileImage(nextImage)
      if (user) {
        setUser({ ...user, profileImage: nextImage })
      }
    }
    reader.readAsDataURL(file)
  }

  async function handleSubmit() {
    if (!canSubmit) return

    setIsSubmitting(true)
    try {
      const nicknameCheck = await userApi.checkNickname(nickname)
      if (!nicknameCheck.data.available) {
        setNicknameCheckStatus('duplicated')
        setError('이미 사용 중인 닉네임이에요')
        setIsSubmitting(false)
        return
      }

      const res = await userApi.updateProfile({ nickname: nickname.trim(), profileImageUrl: profileImage })
      if (user) {
        setUser({ ...user, nickname: res.data.nickname, profileImage: res.data.profileImageUrl ?? profileImage })
      }
      setSignupStatus('ACTIVE')
      navigate(ROUTES.HOME, { replace: true })
    } catch (err: any) {
      const code = err.response?.data?.code
      if (code === 'NICKNAME_DUPLICATED') {
        setError('이미 사용 중인 닉네임이에요')
      } else if (code === 'NICKNAME_INVALID_FORMAT') {
        setError('닉네임 형식이 올바르지 않아요')
      } else {
        setError('오류가 발생했어요. 다시 시도해주세요')
      }
      setIsSubmitting(false)
    }
  }

  return (
    <div className="flex flex-col h-full bg-white">
      {/* Content */}
      <div className="flex-1 flex flex-col px-6 pt-16">
        {/* Title */}
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={0}
        >
          <h1 className="text-[26px] font-extrabold text-gray-900 leading-tight mb-2">
            프로필을 설정해주세요
          </h1>
          <p className="text-[14px] font-medium text-gray-400 mb-10">
            다른 참여자들에게 보여질 이름이에요
          </p>
        </motion.div>

        {/* Profile image */}
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={1}
          className="flex justify-center mb-8"
        >
          <button
            onClick={handleImageClick}
            className="relative w-24 h-24 rounded-full overflow-hidden group"
          >
            {profileImage ? (
              <img
                src={profileImage}
                alt="프로필"
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="w-full h-full bg-gray-100 flex items-center justify-center">
                <TurtleIcon size={40} />
              </div>
            )}
            {/* Overlay */}
            <div className="absolute inset-0 bg-black/0 group-hover:bg-black/20 transition-colors flex items-center justify-center">
              <div className="absolute bottom-0 right-0 w-8 h-8 bg-primary-500 rounded-full flex items-center justify-center shadow-md">
                <Camera size={14} className="text-white" />
              </div>
            </div>
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept="image/*"
            onChange={handleImageChange}
            className="hidden"
          />
        </motion.div>

        {/* Nickname input */}
        <motion.div
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={2}
        >
          <div className="relative">
            <input
              type="text"
              value={nickname}
              onChange={(e) => handleNicknameChange(e.target.value)}
              placeholder="닉네임을 입력해주세요"
              maxLength={10}
              className={`w-full py-4 px-0 text-[18px] font-bold text-gray-900 placeholder-gray-300 border-b-2 transition-colors bg-transparent outline-none ${
                error
                  ? 'border-red-400 focus:border-red-400'
                  : nickname
                    ? 'border-primary-500 focus:border-primary-500'
                    : 'border-gray-200 focus:border-primary-500'
              }`}
            />
            <span className="absolute right-0 bottom-4 text-[12px] font-medium text-gray-300">
              {charCount}/10
            </span>
          </div>

          {/* Error / helper text */}
          <div className="h-6 mt-2">
            {error ? (
              <motion.p
                initial={{ opacity: 0, y: -4 }}
                animate={{ opacity: 1, y: 0 }}
                className="text-[12px] font-semibold text-red-400"
              >
                {error}
              </motion.p>
            ) : nickname && isValid && nicknameCheckStatus === 'available' ? (
              <motion.p
                initial={{ opacity: 0, y: -4 }}
                animate={{ opacity: 1, y: 0 }}
                className="text-[12px] font-semibold text-primary-500"
              >
                사용 가능한 닉네임이에요
              </motion.p>
            ) : (
              <p className="text-[12px] font-medium text-gray-300">
                한글, 영문, 숫자 2~10자
              </p>
            )}
          </div>
        </motion.div>

        {/* Info */}
        <motion.p
          variants={fadeUp}
          initial="hidden"
          animate="visible"
          custom={3}
          className="text-[12px] font-medium text-gray-300 mt-4"
        >
          닉네임과 프로필 사진은 언제든 변경할 수 있어요
        </motion.p>
      </div>

      {/* Bottom button */}
      <motion.div
        variants={fadeUp}
        initial="hidden"
        animate="visible"
        custom={4}
        className="px-6 pb-8 pt-4"
      >
        <motion.button
          whileTap={canSubmit ? { scale: 0.97 } : {}}
          onClick={handleSubmit}
          disabled={!canSubmit}
          className={`w-full py-4 rounded-2xl text-[15px] font-bold transition-all duration-300 ${
            canSubmit
              ? 'bg-primary-500 text-white shadow-[0_8px_32px_rgba(34,197,94,0.3)] hover:bg-primary-600'
              : 'bg-gray-100 text-gray-300 cursor-not-allowed'
          }`}
        >
          {isSubmitting ? '설정 중...' : '시작하기'}
        </motion.button>
      </motion.div>
    </div>
  )
}

