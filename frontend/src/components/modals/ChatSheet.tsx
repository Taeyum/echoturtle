import { useEffect, useRef, useState, useCallback } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { X, Send, Lock } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useAuthStore } from '@/stores/useAuthStore'
import { ROUTES } from '@/constants/routes'
import { useRaidChatSocket } from '@/hooks/useRaidChatSocket'
import type { Raid } from '@/types'

function relativeTime(iso: string) {
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 60000)
  if (diff < 1) return '방금'
  if (diff < 60) return `${diff}분 전`
  return `${Math.floor(diff / 60)}시간 전`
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

  const { messages, connected, canSend, sendMessage } = useRaidChatSocket({
    raidId: raid.raidId,
    enabled: open,
  })

  const [input, setInput] = useState('')
  const [showLoginNudge, setShowLoginNudge] = useState(false)
  const messagesEndRef = useRef<HTMLDivElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  function handleClose() {
    setShowLoginNudge(false)
    onClose()
  }

  useEffect(() => {
    if (!open) return
    setTimeout(() => {
      messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
      if (isLoggedIn) inputRef.current?.focus()
    }, 300)
  }, [open, isLoggedIn])

  useEffect(() => {
    if (!open) return
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, open])

  const scrollToBottom = useCallback(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [])

  function handleSend() {
    const text = input.trim()
    if (!text || !user) return
    const ok = sendMessage({
      userId: user.userId,
      nickname: user.nickname,
      text,
      avatarEmoji: '🐢',
    })
    if (!ok) return
    setInput('')
    setTimeout(scrollToBottom, 50)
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
    handleSend()
  }

  function handleInputFocus() {
    if (!isLoggedIn) {
      setShowLoginNudge(true)
      inputRef.current?.blur()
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
              <div className="flex items-center justify-between px-5 py-4 border-b border-gray-100 flex-shrink-0">
                <div>
                  <p className="text-[15px] font-extrabold text-gray-900">💬 클린업 채팅</p>
                  <p className="text-[11px] font-semibold text-gray-400 mt-0.5">
                    {raid.title} · {raid.participantCount}명 참여 중
                  </p>
                  <p className={`text-[10px] font-bold mt-1 ${connected ? 'text-green-600' : 'text-gray-300'}`}>
                    {connected ? '실시간 연결됨' : '연결 중...'}
                  </p>
                </div>
                <button
                  onClick={handleClose}
                  className="w-8 h-8 flex items-center justify-center rounded-full bg-gray-100"
                >
                  <X size={16} className="text-gray-500" />
                </button>
              </div>

              <div className="min-h-0 flex-1 overflow-y-auto px-4 py-3 space-y-4">
                {messages.length === 0 && (
                  <div className="text-center py-8">
                    <p className="text-[12px] font-semibold text-gray-300">아직 메시지가 없어요. 첫 메시지를 보내보세요.</p>
                  </div>
                )}

                {messages.map((msg) => {
                  const isMine = !!user && msg.userId === user.userId
                  return isMine ? (
                    <div key={msg.id} className="flex justify-end">
                      <div className="max-w-[72%]">
                        <div className="bg-primary-500 text-white text-[13px] font-semibold px-3.5 py-2.5 rounded-xl rounded-tr-sm leading-relaxed">
                          {msg.text}
                        </div>
                        <p className="text-[10px] font-medium text-gray-400 text-right mt-1">
                          {msg.nickname} · {relativeTime(msg.sentAt)}
                        </p>
                      </div>
                    </div>
                  ) : (
                    <div key={msg.id} className="flex gap-2.5 items-start">
                      <div className="w-8 h-8 rounded-full bg-mint-50 border border-primary-100 flex items-center justify-center text-base flex-shrink-0">
                        {msg.avatarEmoji}
                      </div>
                      <div className="max-w-[72%]">
                        <p className="text-[10px] font-bold text-gray-400 mb-1">{msg.nickname}</p>
                        <div className="bg-gray-100 text-gray-800 text-[13px] font-semibold px-3.5 py-2.5 rounded-xl rounded-tl-sm leading-relaxed">
                          {msg.text}
                        </div>
                        <p className="text-[10px] font-medium text-gray-400 mt-1">{relativeTime(msg.sentAt)}</p>
                      </div>
                    </div>
                  )
                })}
                <div ref={messagesEndRef} />
              </div>

              <AnimatePresence>
                {showLoginNudge && !isLoggedIn && (
                  <motion.div
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: 8 }}
                    className="mx-4 mb-2 bg-mint-50 rounded-xl px-4 py-3 flex items-center gap-3 flex-shrink-0"
                  >
                    <Lock size={16} className="text-turtle-eye flex-shrink-0" />
                    <div className="flex-1 min-w-0">
                      <p className="text-[12px] font-extrabold text-turtle-eye">채팅을 보내려면 로그인이 필요해요</p>
                      <p className="text-[11px] font-semibold text-green-600/70">읽기는 누구나 가능해요</p>
                    </div>
                    <button
                      onClick={() => {
                        handleClose()
                        navigate(ROUTES.LOGIN)
                      }}
                      className="px-3 py-1.5 rounded-lg bg-primary-500 text-white text-[11px] font-bold flex-shrink-0"
                    >
                      로그인
                    </button>
                  </motion.div>
                )}
              </AnimatePresence>

              <div className="flex flex-shrink-0 items-center gap-2.5 border-t border-gray-100 bg-white px-4 py-3 safe-bottom">
                <input
                  ref={inputRef}
                  type="text"
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={handleInputKey}
                  onFocus={handleInputFocus}
                  placeholder={isLoggedIn ? '메시지를 입력하세요...' : '로그인하면 채팅할 수 있어요'}
                  readOnly={!isLoggedIn}
                  className="flex-1 bg-gray-100 rounded-full px-4 py-2.5 text-[13px] font-semibold text-gray-800 placeholder:text-gray-400 outline-none focus:bg-gray-100"
                />
                <button
                  onClick={handleSendAttempt}
                  disabled={isLoggedIn && (!input.trim() || !canSend)}
                  className={`w-10 h-10 rounded-full flex items-center justify-center flex-shrink-0 transition-colors ${
                    isLoggedIn && input.trim() && canSend
                      ? 'bg-primary-500 text-white'
                      : 'bg-gray-200 text-gray-400'
                  }`}
                >
                  <Send size={16} />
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
