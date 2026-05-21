import { useEffect, useRef, useState } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { useNavigate } from 'react-router-dom'
import { Camera, MessageCircle, Share2 } from 'lucide-react'
import { buildRoute } from '@/constants/routes'
import type { VerifyResponse } from '@/types'
import ploggingStampPng from '@/assets/plogging_stamp.png'

declare global {
  interface Window {
    Kakao?: {
      isInitialized: () => boolean
      init: (key: string) => void
      Share: {
        sendDefault: (payload: Record<string, unknown>) => void
      }
    }
  }
}

const PARTICLES = [
  { emoji: '🌿', x: -60, y: -80, delay: 0.0, size: 22 },
  { emoji: '✨', x: 60, y: -90, delay: 0.05, size: 18 },
  { emoji: '💧', x: -90, y: -30, delay: 0.1, size: 20 },
  { emoji: '♻️', x: 90, y: -35, delay: 0.05, size: 18 },
  { emoji: '🐢', x: -70, y: 50, delay: 0.15, size: 20 },
  { emoji: '🌊', x: 70, y: 55, delay: 0.1, size: 18 },
  { emoji: '⭐', x: 0, y: -100, delay: 0.0, size: 20 },
  { emoji: '🌱', x: -40, y: 80, delay: 0.2, size: 22 },
  { emoji: '🍃', x: 40, y: 85, delay: 0.15, size: 22 },
]

interface Props {
  open: boolean
  result: VerifyResponse | null
  isLoggedIn: boolean
  initialShareOptions?: boolean
  onClose: () => void
}

async function loadKakaoSdk() {
  const kakaoKey = (import.meta.env.VITE_KAKAO_JAVASCRIPT_KEY || import.meta.env.VITE_KAKAO_MAP_KEY) as string | undefined
  if (!kakaoKey) return null
  if (window.Kakao?.isInitialized()) return window.Kakao

  await new Promise<void>((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>('script[data-kakao-sdk="true"]')
    if (existing) {
      existing.addEventListener('load', () => resolve(), { once: true })
      existing.addEventListener('error', () => reject(new Error('KAKAO_SDK_LOAD_FAILED')), { once: true })
      return
    }

    const script = document.createElement('script')
    script.src = 'https://developers.kakao.com/sdk/js/kakao.min.js'
    script.async = true
    script.dataset.kakaoSdk = 'true'
    script.onload = () => resolve()
    script.onerror = () => reject(new Error('KAKAO_SDK_LOAD_FAILED'))
    document.head.appendChild(script)
  })

  if (!window.Kakao) return null
  if (!window.Kakao.isInitialized()) window.Kakao.init(kakaoKey)
  return window.Kakao
}

function absoluteUrl(path: string) {
  if (/^https?:\/\//i.test(path)) return path
  return `${window.location.origin}${path.startsWith('/') ? path : `/${path}`}`
}

export default function QrCertModal({ open, result, isLoggedIn, initialShareOptions = false, onClose }: Props) {
  const navigate = useNavigate()
  const hasFired = useRef(false)
  const [shareOptionsOpen, setShareOptionsOpen] = useState(false)
  const [sharePending, setSharePending] = useState<'kakao' | 'instagram' | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    if (open) {
      hasFired.current = false
      setShareOptionsOpen(initialShareOptions)
      setNotice(null)
    }
  }, [initialShareOptions, open])

  if (!result) return null

  const raidUrl = `${window.location.origin}${buildRoute.raidDetail(result.raidId)}`
  const shareTitle = '플로깅 참여 완료'
  const shareText = '현장에서 QR 인증으로 플로깅 참여를 완료했어요.'

  const copyRaidLink = async (message = '플로깅 링크를 복사했어요.') => {
    await navigator.clipboard.writeText(`${shareText}\n${raidUrl}`)
    setNotice(message)
    window.setTimeout(() => setNotice(null), 2200)
  }

  const handleOpenRaid = () => {
    onClose()
    navigate(buildRoute.raidDetail(result.raidId))
  }

  const handleKakaoShare = async () => {
    setSharePending('kakao')
    try {
      const kakao = await loadKakaoSdk()
      if (!kakao) {
        await copyRaidLink('카카오 공유를 열 수 없어 링크를 복사했어요.')
        return
      }

      kakao.Share.sendDefault({
        objectType: 'feed',
        content: {
          title: shareTitle,
          description: shareText,
          imageUrl: absoluteUrl(ploggingStampPng),
          link: {
            mobileWebUrl: raidUrl,
            webUrl: raidUrl,
          },
        },
        itemContent: {
          profileText: 'EchoTurtle',
          titleImageUrl: absoluteUrl(ploggingStampPng),
          titleImageText: '플로깅 참여 인증',
          items: [
            { item: '상태', itemOp: '참여 완료' },
            { item: '인증', itemOp: 'QR 인증 완료' },
            { item: '회원', itemOp: isLoggedIn ? '회원 참여' : '비회원 참여' },
          ],
        },
        buttons: [
          {
            title: '플로깅 보러가기',
            link: {
              mobileWebUrl: raidUrl,
              webUrl: raidUrl,
            },
          },
        ],
      })
      setShareOptionsOpen(false)
    } catch {
      await copyRaidLink('카카오 공유에 실패해 링크를 복사했어요.')
    } finally {
      setSharePending(null)
    }
  }

  const handleInstagramShare = async () => {
    setSharePending('instagram')
    try {
      if (navigator.share) {
        await navigator.share({
          title: shareTitle,
          text: `${shareText}\n${raidUrl}`,
          url: raidUrl,
        })
      } else {
        await copyRaidLink('인스타그램에 붙여넣을 링크를 복사했어요.')
      }
      setShareOptionsOpen(false)
    } catch {
      // user cancelled share
    } finally {
      setSharePending(null)
    }
  }

  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 z-50 bg-black/60 backdrop-blur-sm"
            onClick={onClose}
          />

          <motion.div
            initial={{ scale: 0.75, opacity: 0, y: 40 }}
            animate={{ scale: 1, opacity: 1, y: 0 }}
            exit={{ scale: 0.85, opacity: 0, y: 20 }}
            transition={{ type: 'spring', stiffness: 380, damping: 28 }}
            className="pointer-events-none fixed inset-0 z-50 flex items-center justify-center px-6"
          >
            <div
              className="pointer-events-auto relative w-full max-w-[340px] overflow-hidden rounded-3xl bg-white p-7 shadow-float"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="pointer-events-none absolute inset-0 overflow-hidden">
                <div className="absolute -right-10 -top-10 h-40 w-40 rounded-full bg-primary-50 opacity-60" />
                <div className="absolute -bottom-8 -left-8 h-32 w-32 rounded-full bg-mint-50 opacity-80" />
              </div>

              <div className="relative mb-6 flex items-center justify-center" style={{ height: 168 }}>
                {PARTICLES.map((p, i) => (
                  <motion.span
                    key={i}
                    className="absolute select-none"
                    style={{ fontSize: p.size }}
                    initial={{ x: 0, y: 0, opacity: 0, scale: 0 }}
                    animate={{ x: p.x, y: p.y, opacity: [0, 1, 1, 0], scale: [0, 1.2, 1, 0.6] }}
                    transition={{ duration: 1.2, delay: p.delay, ease: [0.2, 0.8, 0.4, 1] }}
                  >
                    {p.emoji}
                  </motion.span>
                ))}

                <motion.div
                  animate={{ y: [0, -8, 0, -4, 0], rotate: [-2, 2, -1, 0] }}
                  transition={{ duration: 1.6, repeat: 2, ease: 'easeInOut' }}
                  className="z-10 flex h-[164px] w-[164px] select-none items-center justify-center overflow-hidden rounded-full bg-emerald-50 shadow-[0_18px_34px_rgba(15,118,110,0.18)]"
                >
                  <img
                    src={ploggingStampPng}
                    alt="플로깅 참여 인증"
                    className="h-full w-full object-cover"
                  />
                </motion.div>
              </div>

              <div className="relative mb-6 text-center">
                <motion.p
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.3 }}
                  className="mb-2 text-[19px] font-extrabold leading-snug text-gray-900"
                >
                  참여 인증 완료!
                </motion.p>
                <motion.p
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.4 }}
                  className="text-[13px] font-semibold leading-relaxed text-gray-400"
                >
                  QR 인증이 완료됐어요.
                </motion.p>

                {result.actorStateAtCreation === 'GUEST' && (
                  <motion.div
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ delay: 0.5 }}
                    className="mt-3 rounded-xl bg-mint-50 px-4 py-2.5 text-[12px] font-bold text-turtle-eye"
                  >
                    비회원 참여도 정상적으로 인증됐어요.
                  </motion.div>
                )}

                {notice && (
                  <p className="mt-3 rounded-xl bg-gray-900 px-3 py-2 text-[11px] font-bold text-white">
                    {notice}
                  </p>
                )}
              </div>

              <motion.div
                initial={{ opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: 0.5 }}
                className="relative space-y-2.5"
              >
                {!shareOptionsOpen ? (
                  <>
                    <button
                      onClick={handleOpenRaid}
                      className="w-full rounded-xl bg-primary-500 py-3.5 text-[14px] font-extrabold text-white shadow-sm transition-transform active:scale-[0.97]"
                    >
                      플로깅 페이지 보기
                    </button>

                    <button
                      onClick={() => setShareOptionsOpen(true)}
                      className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-mint-50 py-3 text-[13px] font-bold text-turtle-eye transition-transform active:scale-[0.97]"
                    >
                      <Share2 size={15} />
                      공유하기
                    </button>

                    <button
                      onClick={onClose}
                      className="w-full rounded-xl bg-gray-100 py-3 text-[13px] font-bold text-gray-500 transition-transform active:scale-[0.97]"
                    >
                      닫기
                    </button>
                  </>
                ) : (
                  <>
                    <button
                      onClick={handleKakaoShare}
                      disabled={sharePending !== null}
                      className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#FEE500] py-3.5 text-[13px] font-black text-[#371D1E] transition-transform active:scale-[0.97] disabled:opacity-60"
                    >
                      <MessageCircle size={17} />
                      {sharePending === 'kakao' ? '카카오톡 여는 중' : '카카오톡 공유하기'}
                    </button>

                    <button
                      onClick={handleInstagramShare}
                      disabled={sharePending !== null}
                      className="flex w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-[#F58529] via-[#DD2A7B] to-[#8134AF] py-3.5 text-[13px] font-black text-white transition-transform active:scale-[0.97] disabled:opacity-60"
                    >
                      <Camera size={17} />
                      {sharePending === 'instagram' ? '공유 준비 중' : '인스타그램 공유하기'}
                    </button>

                    <button
                      onClick={() => setShareOptionsOpen(false)}
                      disabled={sharePending !== null}
                      className="w-full rounded-xl bg-gray-100 py-3 text-[13px] font-bold text-gray-500 transition-transform active:scale-[0.97] disabled:opacity-60"
                    >
                      돌아가기
                    </button>
                  </>
                )}
              </motion.div>
            </div>
          </motion.div>
        </>
      )}
    </AnimatePresence>
  )
}
