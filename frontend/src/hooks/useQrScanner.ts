import { useRef, useCallback, useEffect } from 'react'
import jsQR from 'jsqr'

interface UseQrScannerOptions {
  onScan: (code: string) => void
}

export function useQrScanner({ onScan }: UseQrScannerOptions) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const streamRef = useRef<MediaStream | null>(null)
  const rafRef = useRef<number>(0)
  const scanningRef = useRef(false)
  const onScanRef = useRef(onScan)
  onScanRef.current = onScan

  const stop = useCallback(() => {
    scanningRef.current = false
    cancelAnimationFrame(rafRef.current)
    streamRef.current?.getTracks().forEach((t) => t.stop())
    streamRef.current = null
    if (videoRef.current) {
      videoRef.current.srcObject = null
    }
  }, [])

  const start = useCallback(async () => {
    if (scanningRef.current) return

    const stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
    })

    streamRef.current = stream
    scanningRef.current = true

    const video = videoRef.current
    if (!video) { stop(); return }

    video.srcObject = stream
    await video.play()

    const canvas = document.createElement('canvas')
    const ctx = canvas.getContext('2d', { willReadFrequently: true })!

    const tick = () => {
      if (!scanningRef.current) return
      if (video.readyState === video.HAVE_ENOUGH_DATA) {
        canvas.width = video.videoWidth
        canvas.height = video.videoHeight
        ctx.drawImage(video, 0, 0, canvas.width, canvas.height)
        const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height)
        const code = jsQR(imageData.data, imageData.width, imageData.height, {
          inversionAttempts: 'dontInvert',
        })
        if (code?.data) {
          onScanRef.current(code.data)
          return
        }
      }
      rafRef.current = requestAnimationFrame(tick)
    }

    rafRef.current = requestAnimationFrame(tick)
  }, [stop])

  useEffect(() => () => stop(), [stop])

  return { videoRef, start, stop }
}
