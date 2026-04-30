import { useEffect, useRef, useState } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { X, Camera, Globe, Lock, CheckCircle2 } from 'lucide-react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { recordApi } from '@/api/record'
import { FEATURES } from '@/config/features'
import type { Visibility } from '@/types'

const IMAGE_ACCEPT_BASE = 'image/jpeg,image/png,image/webp'
const IMAGE_ACCEPT_WITH_HEIC = `${IMAGE_ACCEPT_BASE},image/heic,image/heif`

interface Props {
  open: boolean
  raidId: string
  allowParticipantOnly?: boolean
  onClose: () => void
  onSuccess?: () => void
}

export default function UploadSheet({
  open,
  raidId,
  allowParticipantOnly = true,
  onClose,
  onSuccess,
}: Props) {
  const queryClient = useQueryClient()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [preview, setPreview] = useState<string | null>(null)
  const [file, setFile] = useState<File | null>(null)
  const [visibility, setVisibility] = useState<Visibility>('PUBLIC')
  const [done, setDone] = useState(false)

  useEffect(() => {
    if (!allowParticipantOnly && visibility === 'PARTICIPANTS_ONLY') {
      setVisibility('PUBLIC')
    }
  }, [allowParticipantOnly, visibility])

  function handleFileChange(e: React.ChangeEvent<HTMLInputElement>) {
    const nextFile = e.target.files?.[0]
    if (!nextFile) return
    setFile(nextFile)
    setPreview(URL.createObjectURL(nextFile))
  }

  const mutation = useMutation({
    mutationFn: () => {
      if (!file) throw new Error('no file')
      return recordApi.uploadRaidPhoto(raidId, file, visibility)
    },
    onSuccess: () => {
      setDone(true)
      queryClient.invalidateQueries({ queryKey: ['record', 'citizen', raidId, 'photos'] })
      onSuccess?.()
    },
  })

  function handleClose() {
    setPreview(null)
    setFile(null)
    setVisibility('PUBLIC')
    setDone(false)
    mutation.reset()
    onClose()
  }

  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 z-[60] bg-black/50 backdrop-blur-[2px]"
            onClick={handleClose}
          />

          <div className="fixed inset-x-0 bottom-0 z-[70] flex justify-center" onClick={(e) => e.stopPropagation()}>
            <motion.div
              initial={{ y: '100%' }} animate={{ y: 0 }} exit={{ y: '100%' }}
              transition={{ type: 'spring', stiffness: 340, damping: 32 }}
              className="w-full max-w-[430px]"
            >
              <div className="overflow-hidden rounded-t-3xl bg-white shadow-float">
                <div className="flex justify-center pt-3 pb-1">
                  <div className="w-10 h-1 rounded-full bg-gray-200" />
                </div>

                <div className="flex items-center justify-between px-5 py-3 border-b border-gray-100">
                  <p className="text-[16px] font-extrabold text-gray-900">📷 클린업 사진 올리기</p>
                  <button onClick={handleClose} className="w-8 h-8 flex items-center justify-center rounded-full bg-gray-100">
                    <X size={16} className="text-gray-500" />
                  </button>
                </div>

                <div className="px-5 py-4 space-y-4">
                  {done ? (
                    <motion.div
                      initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }}
                      className="flex flex-col items-center py-6 text-center"
                    >
                      <div className="text-[52px] mb-3">🐢</div>
                      <p className="text-[18px] font-extrabold text-gray-900 mb-1">사진이 올라갔어요!</p>
                      <p className="text-[13px] font-semibold text-gray-400 mb-4">
                        {visibility === 'PUBLIC' ? '전체 공개로 업로드됐어요 ✓' : '참여자만 볼 수 있게 업로드됐어요 🔒'}
                      </p>
                      <CheckCircle2 size={36} className="text-primary-500 mb-4" />
                      <button onClick={handleClose} className="w-full py-3.5 rounded-xl bg-gray-100 text-gray-600 text-[14px] font-bold">
                        닫기
                      </button>
                    </motion.div>
                  ) : (
                    <>
                      <div>
                        <input
                          ref={fileInputRef}
                          type="file"
                          accept={FEATURES.heicUpload ? IMAGE_ACCEPT_WITH_HEIC : IMAGE_ACCEPT_BASE}
                          capture="environment"
                          onChange={handleFileChange}
                          className="hidden"
                        />
                        <button
                          onClick={() => fileInputRef.current?.click()}
                          className={`w-full rounded-2xl overflow-hidden flex items-center justify-center transition-all ${
                            preview ? 'h-[200px]' : 'h-[150px] border-2 border-dashed border-gray-200 bg-gray-50 active:bg-gray-100'
                          }`}
                        >
                          {preview ? (
                            <img src={preview} alt="preview" className="w-full h-full object-cover" />
                          ) : (
                            <div className="flex flex-col items-center gap-2 text-gray-400">
                              <Camera size={32} strokeWidth={1.5} />
                              <p className="text-[13px] font-semibold">사진 촬영 / 갤러리 선택</p>
                              <p className="text-[11px] font-medium text-gray-300">
                                {FEATURES.heicUpload ? 'jpg · png · webp · heic · 최대 15MB' : 'jpg · png · webp · 최대 15MB'}
                              </p>
                            </div>
                          )}
                        </button>
                        {preview && (
                          <button
                            onClick={() => fileInputRef.current?.click()}
                            className="mt-1.5 w-full text-center text-[12px] font-semibold text-primary-500"
                          >
                            다시 선택
                          </button>
                        )}
                      </div>

                      <div>
                        <p className="text-[13px] font-extrabold text-gray-700 mb-2">공개 설정</p>
                        <div className="grid grid-cols-2 gap-2">
                          {([
                            { value: 'PUBLIC' as Visibility, label: '전체 공개', desc: '모든 사용자가 볼 수 있어요', Icon: Globe, disabled: false },
                            {
                              value: 'PARTICIPANTS_ONLY' as Visibility,
                              label: '참여자만',
                              desc: allowParticipantOnly
                                ? '이 클린업 참여자만 볼 수 있어요'
                                : '이 클린업 참여자만 선택할 수 있어요',
                              Icon: Lock,
                              disabled: !allowParticipantOnly,
                            },
                          ] as const).map(({ value, label, desc, Icon, disabled }) => (
                            <button
                              key={value}
                              type="button"
                              onClick={() => {
                                if (!disabled) setVisibility(value)
                              }}
                              disabled={disabled}
                              className={`p-3.5 rounded-xl border-2 text-left transition-all ${
                                disabled
                                  ? 'cursor-not-allowed border-gray-100 bg-gray-50 opacity-55'
                                  : ''
                              } ${
                                visibility === value
                                  ? 'border-primary-500 bg-primary-50'
                                  : 'border-gray-100 bg-white'
                              }`}
                            >
                              <Icon size={16} className={visibility === value && !disabled ? 'text-primary-600 mb-1.5' : 'text-gray-400 mb-1.5'} />
                              <p className={`text-[12px] font-extrabold ${visibility === value && !disabled ? 'text-primary-700' : 'text-gray-700'}`}>{label}</p>
                              <p className="text-[10px] font-medium text-gray-400 mt-0.5 leading-snug">{desc}</p>
                            </button>
                          ))}
                        </div>
                        {!allowParticipantOnly && (
                          <p className="mt-2 text-[11px] font-medium text-amber-600">
                            참여자 전용 사진은 실제 참여자로 등록된 계정만 조회할 수 있어요.
                          </p>
                        )}
                      </div>

                      {mutation.isError && (
                        <p className="text-[12px] font-semibold text-red-500 text-center">업로드 실패. 다시 시도해주세요.</p>
                      )}

                      <button
                        onClick={() => mutation.mutate()}
                        disabled={!file || mutation.isPending}
                        className={`w-full py-4 rounded-xl text-[14px] font-extrabold shadow-sm transition-all mb-2 ${
                          file && !mutation.isPending
                            ? 'bg-primary-500 text-white active:scale-[0.97]'
                            : 'bg-gray-100 text-gray-400 cursor-not-allowed'
                        }`}
                      >
                        {mutation.isPending ? '업로드 중...' : '사진 올리기'}
                      </button>
                    </>
                  )}
                </div>
              </div>
            </motion.div>
          </div>
        </>
      )}
    </AnimatePresence>
  )
}
