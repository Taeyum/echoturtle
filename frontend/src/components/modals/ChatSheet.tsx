import { useCallback, useEffect, useRef, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { Camera, Lock, Send, X } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import UploadSheet from '@/components/modals/UploadSheet'
import { ROUTES } from '@/constants/routes'
import { useRaidChatSocket } from '@/hooks/useRaidChatSocket'
import { useAuthStore } from '@/stores/useAuthStore'
import type { ChatPhotoResponse, Raid } from '@/types'
import { CHAT_GRACE_HOURS, isRaidChatClosed } from '@/utils/raidTiming'

function relativeTime(iso: string) {
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 60000)
  if (diff >= 1440) return `${Math.floor(diff / 1440)}일 전`
  if (diff < 1) return '방금'
  if (diff < 60) return `${diff}분 전`
  return `${Math.floor(diff / 60)}시간 전`
}

function isPhotoMessageContent(content: string) {
  return content.includes('/chat/raids/') && content.includes('/photos/')
}

function chatRelativeTime(iso: string) {
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 60000)
  if (diff < 1) return '방금'
  if (diff < 60) return `${diff}분 전`
  const hours = Math.floor(diff / 60)
  if (hours < 24) return `${hours}시간 전`
  return `${Math.floor(hours / 24)}일 전`
}

function ChatAvatar({
  nickname,
  profileImageUrl,
  avatarEmoji,
}: {
  nickname: string
  profileImageUrl: string | null
  avatarEmoji: string
}) {
  if (profileImageUrl) {
    return (
      <img
        src={profileImageUrl}
        alt={`${nickname} 프로필`}
        className="h-8 w-8 flex-shrink-0 rounded-full border border-primary-100 object-cover"
      />
    )
  }

  return (
    <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full border border-primary-100 bg-mint-50 text-base">
      {avatarEmoji}
    </div>
  )
}

interface Props {
  open: boolean
  raid: Raid
  onClose: () => void
}

export default function ChatSheet({ open, raid, onClose }: Props) {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const user = useAuthStore((s) => s.user)

  const { messages, connected, isLoading, loadError, canSend, sendMessage, sendError, clearSendError } = useRaidChatSocket({
    raidId: raid.raidId,
    enabled: open,
  })

  const [input, setInput] = useState('')
  const [showUpload, setShowUpload] = useState(false)
  const [showLoginNudge, setShowLoginNudge] = useState(false)
  const [selectedPhotoSrc, setSelectedPhotoSrc] = useState<string | null>(null)
  const messagesEndRef = useRef<HTMLDivElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)
  const isRaidClosed = isRaidChatClosed(raid)
  const canSendMessage = isLoggedIn && !isRaidClosed && canSend
  const statusToneClass = isRaidClosed
    ? 'text-red-500'
    : !isLoggedIn
      ? 'text-amber-500'
      : connected
        ? 'text-green-600'
        : 'text-gray-400'
  const statusLabel = isRaidClosed
    ? '채팅 가능 시간이 종료되었어요'
    : !isLoggedIn
      ? '읽기 전용 · 로그인하면 채팅할 수 있어요'
      : connected
        ? '실시간 연결됨'
        : '실시간 재연결 중...'

  function handleClose() {
    setShowLoginNudge(false)
    setSelectedPhotoSrc(null)
    clearSendError()
    onClose()
  }

  useEffect(() => {
    if (!open) return
    const timer = window.setTimeout(() => {
      messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
      if (isLoggedIn) inputRef.current?.focus()
    }, 300)
    return () => window.clearTimeout(timer)
  }, [open, isLoggedIn])

  useEffect(() => {
    if (!open) return
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, open])

  const scrollToBottom = useCallback(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [])

  async function handleSend() {
    const text = input.trim()
    if (!text || !user || isRaidClosed) return
    const ok = await sendMessage({ text })
    if (!ok) return
    setInput('')
    setTimeout(scrollToBottom, 50)
  }

  async function handlePhotoUploaded(photo?: ChatPhotoResponse) {
    if (!photo) return false
    const ok = await sendMessage({ text: photo.imageUrl })
    if (!ok) return false
    setShowUpload(false)
    setTimeout(scrollToBottom, 50)
    return true
  }

  function handleInputKey(e: React.KeyboardEvent) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      handleSendAttempt()
    }
  }

  function handleSendAttempt() {
    if (!isLoggedIn) {
      setShowLoginNudge(true)
      return
    }
    void handleSend()
  }

  function handleInputFocus() {
    if (!isLoggedIn) {
      setShowLoginNudge(true)
      inputRef.current?.blur()
      return
    }

    if (isRaidClosed) {
      inputRef.current?.blur()
    }
  }

  function handleUploadAttempt() {
    if (!isLoggedIn) {
      setShowLoginNudge(true)
      return
    }

    if (isRaidClosed) return
    setShowUpload(true)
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
            className="fixed inset-0 z-[60] bg-black/50 backdrop-blur-[2px]"
            onClick={handleClose}
          />

          <div className="fixed inset-x-0 bottom-0 z-[70] flex justify-center" onClick={(e) => e.stopPropagation()}>
            <motion.div
              initial={{ y: '100%' }}
              animate={{ y: 0 }}
              exit={{ y: '100%' }}
              transition={{ type: 'spring', stiffness: 340, damping: 32 }}
              className="flex w-full max-w-[430px] flex-col"
              style={{ height: '75dvh' }}
            >
              <div className="flex h-full min-h-0 flex-col overflow-hidden rounded-t-3xl bg-white shadow-float">
                <div className="flex flex-shrink-0 items-center justify-between border-b border-gray-100 px-5 py-4">
                  <div>
                    <p className="text-[15px] font-extrabold text-gray-900">{raid.title}</p>
                    <p className="mt-0.5 text-[11px] font-semibold text-gray-400">{raid.participantCount}명 참여 중</p>
                    <p className={`mt-1 text-[10px] font-bold ${statusToneClass}`}>{statusLabel}</p>
                  </div>
                  <button
                    type="button"
                    onClick={handleClose}
                    className="flex h-8 w-8 items-center justify-center rounded-full bg-gray-100"
                  >
                    <X size={16} className="text-gray-500" />
                  </button>
                </div>

                <div className="min-h-0 flex-1 space-y-4 overflow-y-auto px-4 py-3">
                  {!isLoading && !loadError && messages.length === 0 && (
                    <div className="py-8 text-center">
                      <p className="text-[12px] font-semibold text-gray-300">아직 메시지가 없어요. 첫 메시지를 보내보세요.</p>
                    </div>
                  )}

                  {!isLoading && loadError && (
                    <div className="py-8 text-center">
                      <p className="text-[12px] font-semibold text-red-500">{loadError}</p>
                    </div>
                  )}

                  {messages.map((msg) => {
                    const isMine = !!user && msg.senderId === user.userId
                    const isPhotoMessage = isPhotoMessageContent(msg.content)
                    const photoSrc = msg.content

                    return isMine ? (
                      <div key={msg.messageId} className="flex justify-end">
                        <div className="max-w-[72%]">
                          {isPhotoMessage ? (
                            <button type="button" onClick={() => setSelectedPhotoSrc(photoSrc)} className="block">
                              <img
                                src={photoSrc}
                                alt="채팅 이미지"
                                className="max-h-52 w-auto rounded-2xl rounded-br-sm object-cover shadow-sm"
                              />
                            </button>
                          ) : (
                            <div className="rounded-xl rounded-tr-sm bg-primary-500 px-3.5 py-2.5 text-[13px] font-semibold leading-relaxed text-white">
                              {msg.content}
                            </div>
                          )}
                          <p className="mt-1 text-right text-[10px] font-medium text-gray-400">
                            {msg.senderNickname} · {relativeTime(msg.sentAt)}
                          </p>
                        </div>
                      </div>
                    ) : (
                      <div key={msg.messageId} className="flex items-start gap-2.5">
                        <ChatAvatar
                          nickname={msg.senderNickname}
                          profileImageUrl={msg.senderProfileImageUrl}
                          avatarEmoji={msg.avatarEmoji}
                        />
                        <div className="max-w-[72%]">
                          <p className="mb-1 text-[10px] font-bold text-gray-400">{msg.senderNickname}</p>
                          {isPhotoMessage ? (
                            <button type="button" onClick={() => setSelectedPhotoSrc(photoSrc)} className="block">
                              <img
                                src={photoSrc}
                                alt="채팅 이미지"
                                className="max-h-52 w-auto rounded-2xl rounded-tl-sm object-cover shadow-sm"
                              />
                            </button>
                          ) : (
                            <div className="rounded-xl rounded-tl-sm bg-gray-100 px-3.5 py-2.5 text-[13px] font-semibold leading-relaxed text-gray-800">
                              {msg.content}
                            </div>
                          )}
                          <p className="mt-1 text-[10px] font-medium text-gray-400">{chatRelativeTime(msg.sentAt)}</p>
                        </div>
                      </div>
                    )
                  })}
                  <div ref={messagesEndRef} />
                </div>

                {isRaidClosed && (
                  <div className="mx-4 mb-2 rounded-xl bg-red-50 px-4 py-3 text-[12px] font-semibold text-red-500">
                    플로깅 채팅 가능 시간이 종료되었어요. 종료 후 {CHAT_GRACE_HOURS}시간까지만 대화할 수 있어요.
                  </div>
                )}

                {sendError && (
                  <div className="mx-4 mb-2 rounded-xl bg-red-50 px-4 py-3 text-[12px] font-semibold text-red-500">
                    {sendError}
                  </div>
                )}

                <AnimatePresence>
                  {showLoginNudge && !isLoggedIn && (
                    <motion.div
                      initial={{ opacity: 0, y: 8 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, y: 8 }}
                      className="mx-4 mb-2 flex flex-shrink-0 items-center gap-3 rounded-xl bg-mint-50 px-4 py-3"
                    >
                      <Lock size={16} className="flex-shrink-0 text-turtle-eye" />
                      <div className="min-w-0 flex-1">
                        <p className="text-[12px] font-extrabold text-turtle-eye">채팅을 보내려면 로그인이 필요해요</p>
                        <p className="text-[11px] font-semibold text-green-600/70">읽기는 누구나 가능해요</p>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          handleClose()
                          navigate(ROUTES.LOGIN)
                        }}
                        className="flex-shrink-0 rounded-lg bg-primary-500 px-3 py-1.5 text-[11px] font-bold text-white"
                      >
                        로그인
                      </button>
                    </motion.div>
                  )}
                </AnimatePresence>

                <div className="safe-bottom flex flex-shrink-0 items-center gap-2.5 border-t border-gray-100 bg-white px-4 py-3">
                  <button
                    type="button"
                    onClick={handleUploadAttempt}
                    disabled={isRaidClosed}
                    className={`flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-full transition-colors ${
                      !isRaidClosed ? 'bg-gray-100 text-gray-500' : 'bg-gray-100 text-gray-300'
                    }`}
                  >
                    <Camera size={16} />
                  </button>
                  <input
                    ref={inputRef}
                    type="text"
                    value={input}
                    onChange={(e) => setInput(e.target.value)}
                    onKeyDown={handleInputKey}
                    onFocus={handleInputFocus}
                    placeholder={isLoggedIn ? '메시지를 입력하세요...' : '로그인하면 채팅할 수 있어요'}
                    readOnly={!isLoggedIn || isRaidClosed}
                    className="flex-1 rounded-full bg-gray-100 px-4 py-2.5 text-[13px] font-semibold text-gray-800 outline-none placeholder:text-gray-400 focus:bg-gray-100"
                  />
                  <button
                    type="button"
                    onClick={handleSendAttempt}
                    disabled={isLoggedIn && (!input.trim() || !canSendMessage)}
                    className={`flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-full transition-colors ${
                      isLoggedIn && input.trim() && canSendMessage ? 'bg-primary-500 text-white' : 'bg-gray-200 text-gray-400'
                    }`}
                  >
                    <Send size={16} />
                  </button>
                </div>
              </div>
            </motion.div>
          </div>

          <UploadSheet
            open={showUpload}
            raidId={raid.raidId}
            showVisibilitySettings={false}
            onClose={() => setShowUpload(false)}
            onSuccess={(photo) => {
              return handlePhotoUploaded(photo)
            }}
          />

          <AnimatePresence>
            {selectedPhotoSrc && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                className="fixed inset-0 z-[80] bg-black/90 backdrop-blur-sm"
                onClick={() => setSelectedPhotoSrc(null)}
              >
                <div className="absolute inset-x-0 top-0 flex items-center justify-end px-4 pb-3 pt-4">
                  <button
                    type="button"
                    onClick={() => setSelectedPhotoSrc(null)}
                    className="flex h-10 w-10 items-center justify-center rounded-full bg-white/12 text-white"
                    aria-label="사진 닫기"
                  >
                    <X size={20} />
                  </button>
                </div>

                <div className="flex h-full items-center justify-center px-4 pb-8 pt-20" onClick={(event) => event.stopPropagation()}>
                  <motion.img
                    initial={{ opacity: 0, scale: 0.96 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={{ opacity: 0, scale: 0.96 }}
                    transition={{ duration: 0.2, ease: 'easeOut' }}
                    src={selectedPhotoSrc}
                    alt=""
                    className="max-h-full w-full max-w-5xl rounded-2xl object-contain"
                  />
                </div>
              </motion.div>
            )}
          </AnimatePresence>
        </>
      )}
    </AnimatePresence>
  )
}
