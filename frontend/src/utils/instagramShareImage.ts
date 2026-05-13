import { apiClient } from '@/api/client'
import type { Raid } from '@/types'
import { loadKakaoBasicMap } from '@/utils/kakaoMap'

const CARD_WIDTH = 1080
const CARD_HEIGHT = 1350
const MAP_WIDTH = 928
const MAP_HEIGHT = 420

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, width: number, height: number, radius: number) {
  const r = Math.min(radius, width / 2, height / 2)
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.arcTo(x + width, y, x + width, y + height, r)
  ctx.arcTo(x + width, y + height, x, y + height, r)
  ctx.arcTo(x, y + height, x, y, r)
  ctx.arcTo(x, y, x + width, y, r)
  ctx.closePath()
}

function drawText(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  y: number,
  maxWidth: number,
  lineHeight: number,
  maxLines = 2,
) {
  const chars = Array.from(text)
  const lines: string[] = []
  let current = ''

  chars.forEach((char) => {
    const next = current + char
    if (ctx.measureText(next).width > maxWidth && current) {
      lines.push(current)
      current = char
      return
    }
    current = next
  })
  if (current) lines.push(current)

  const visible = lines.slice(0, maxLines)
  if (lines.length > maxLines) {
    let clipped = visible[maxLines - 1]
    while (ctx.measureText(`${clipped}...`).width > maxWidth && clipped.length > 0) {
      clipped = clipped.slice(0, -1)
    }
    visible[maxLines - 1] = `${clipped}...`
  }

  visible.forEach((line, index) => {
    ctx.fillText(line, x, y + index * lineHeight)
  })
}

function drawMapPlaceholder(ctx: CanvasRenderingContext2D, x: number, y: number, width: number, height: number) {
  roundRect(ctx, x, y, width, height, 42)
  ctx.fillStyle = '#f3fbf7'
  ctx.fill()

  ctx.save()
  roundRect(ctx, x, y, width, height, 42)
  ctx.clip()

  ctx.strokeStyle = '#d8e7df'
  ctx.lineWidth = 5
  for (let i = -80; i < width + height; i += 96) {
    ctx.beginPath()
    ctx.moveTo(x + i, y)
    ctx.lineTo(x + i + height * 0.55, y + height)
    ctx.stroke()
  }

  ctx.strokeStyle = '#9bd6a8'
  ctx.lineWidth = 32
  ctx.beginPath()
  ctx.moveTo(x - 20, y + height * 0.73)
  ctx.bezierCurveTo(x + width * 0.25, y + height * 0.62, x + width * 0.52, y + height * 0.82, x + width + 20, y + height * 0.65)
  ctx.stroke()

  ctx.strokeStyle = '#f5d76e'
  ctx.lineWidth = 22
  ctx.beginPath()
  ctx.moveTo(x + width * 0.26, y - 20)
  ctx.bezierCurveTo(x + width * 0.31, y + height * 0.28, x + width * 0.22, y + height * 0.55, x + width * 0.36, y + height + 20)
  ctx.stroke()

  drawPin(ctx, x + width * 0.5, y + height * 0.45, 1.1)
  ctx.restore()
}

function drawPin(ctx: CanvasRenderingContext2D, x: number, y: number, scale = 1) {
  ctx.save()
  ctx.fillStyle = '#5ab7ad'
  ctx.beginPath()
  ctx.arc(x, y, 42 * scale, Math.PI * 0.78, Math.PI * 2.22)
  ctx.lineTo(x, y + 84 * scale)
  ctx.closePath()
  ctx.fill()
  ctx.fillStyle = '#ffffff'
  ctx.beginPath()
  ctx.arc(x, y, 16 * scale, 0, Math.PI * 2)
  ctx.fill()
  ctx.restore()
}

function drawMetric(ctx: CanvasRenderingContext2D, x: number, y: number, width: number, value: string, label: string, color: string) {
  roundRect(ctx, x, y, width, 178, 34)
  ctx.fillStyle = 'rgba(255,255,255,0.62)'
  ctx.fill()
  ctx.strokeStyle = 'rgba(255,255,255,0.78)'
  ctx.lineWidth = 2
  ctx.stroke()

  ctx.fillStyle = color
  ctx.font = '800 46px Arial, sans-serif'
  ctx.textAlign = 'center'
  ctx.fillText(value, x + width / 2, y + 84)
  ctx.fillStyle = '#8a98aa'
  ctx.font = '800 25px Arial, sans-serif'
  ctx.fillText(label, x + width / 2, y + 130)
}

function canvasToBlob(canvas: HTMLCanvasElement) {
  return new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((blob) => {
      if (!blob) {
        reject(new Error('IMAGE_CREATE_FAILED'))
        return
      }
      resolve(blob)
    }, 'image/png')
  })
}

function loadImageFromBlob(blob: Blob) {
  return new Promise<HTMLImageElement>((resolve, reject) => {
    const url = URL.createObjectURL(blob)
    const img = new Image()
    img.onload = () => {
      URL.revokeObjectURL(url)
      resolve(img)
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('PROXIED_MAP_IMAGE_LOAD_FAILED'))
    }
    img.src = url
  })
}

function normalizeKakaoMapSource(source: string) {
  if (source.startsWith('http://map') && source.includes('.daum.net/')) {
    return source.replace('http://', 'https://')
  }
  return source
}

async function getKakaoStaticMapSource(raid: Raid) {
  await loadKakaoBasicMap()

  const container = document.createElement('div')
  container.style.position = 'fixed'
  container.style.left = '-10000px'
  container.style.top = '-10000px'
  container.style.width = `${MAP_WIDTH}px`
  container.style.height = `${MAP_HEIGHT}px`
  container.style.overflow = 'hidden'
  document.body.appendChild(container)

  try {
    const center = new window.kakao.maps.LatLng(raid.lat, raid.lng)
    new window.kakao.maps.StaticMap(container, {
      center,
      level: 2,
      marker: {
        position: center,
        text: raid.location || raid.title,
      },
    })

    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const deadline = window.setTimeout(() => {
        observer.disconnect()
        reject(new Error('KAKAO_STATIC_MAP_TIMEOUT'))
      }, 3000)

      const pickImage = () => {
        const images = Array.from(container.querySelectorAll<HTMLImageElement>('img[src]'))
        const found = images.find((image) => image.src.includes('/map/imageservice') || image.src.includes('imageservice?'))
        if (!found) return false
        window.clearTimeout(deadline)
        observer.disconnect()
        resolve(found)
        return true
      }

      const observer = new MutationObserver(pickImage)
      observer.observe(container, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] })
      pickImage()
    })

    return normalizeKakaoMapSource(img.src)
  } finally {
    container.remove()
  }
}

async function loadKakaoStaticMapImage(raid: Raid) {
  const source = await getKakaoStaticMapSource(raid)
  const response = await apiClient.get<Blob>('/share/map-image', {
    params: { source },
    responseType: 'blob',
  })
  return loadImageFromBlob(response.data)
}

function drawMapImage(ctx: CanvasRenderingContext2D, image: HTMLImageElement, x: number, y: number, width: number, height: number) {
  ctx.save()
  roundRect(ctx, x, y, width, height, 42)
  ctx.clip()
  ctx.drawImage(image, x, y, width, height)
  ctx.restore()
  drawPin(ctx, x + width / 2, y + height / 2 - 22, 1.05)
}

export async function createRaidInstagramShareImage(raid: Raid, timeLabel: string, remainingLabel: string) {
  const mapImage = await loadKakaoStaticMapImage(raid).catch((error) => {
    console.warn('[InstagramShare] Kakao static map unavailable, using fallback map:', error)
    return null
  })

  const canvas = document.createElement('canvas')
  canvas.width = CARD_WIDTH
  canvas.height = CARD_HEIGHT
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('CANVAS_NOT_SUPPORTED')

  const bg = ctx.createLinearGradient(0, 0, CARD_WIDTH, CARD_HEIGHT)
  bg.addColorStop(0, '#f7fffb')
  bg.addColorStop(0.45, '#e9f8ff')
  bg.addColorStop(1, '#edfdf6')
  ctx.fillStyle = bg
  ctx.fillRect(0, 0, CARD_WIDTH, CARD_HEIGHT)

  ctx.fillStyle = 'rgba(77, 205, 160, 0.16)'
  ctx.beginPath()
  ctx.arc(135, 170, 220, 0, Math.PI * 2)
  ctx.fill()
  ctx.fillStyle = 'rgba(56, 189, 248, 0.14)'
  ctx.beginPath()
  ctx.arc(945, 520, 280, 0, Math.PI * 2)
  ctx.fill()

  roundRect(ctx, 30, 34, 1020, 1282, 44)
  ctx.fillStyle = 'rgba(255,255,255,0.62)'
  ctx.fill()
  ctx.strokeStyle = 'rgba(255,255,255,0.9)'
  ctx.lineWidth = 3
  ctx.stroke()

  ctx.fillStyle = '#0f172a'
  ctx.textAlign = 'left'
  ctx.font = '900 44px Arial, sans-serif'
  ctx.fillText('EchoTurtle', 76, 126)
  ctx.fillStyle = '#4f8f70'
  ctx.font = '800 28px Arial, sans-serif'
  ctx.fillText('함께 만드는 깨끗한 동네', 76, 168)

  ctx.fillStyle = '#06101f'
  ctx.font = '900 72px Arial, sans-serif'
  drawText(ctx, raid.title, 76, 270, 928, 80, 2)

  const mapX = 76
  const mapY = 386
  if (mapImage) {
    drawMapImage(ctx, mapImage, mapX, mapY, MAP_WIDTH, MAP_HEIGHT)
  } else {
    drawMapPlaceholder(ctx, mapX, mapY, MAP_WIDTH, MAP_HEIGHT)
  }

  ctx.fillStyle = '#374151'
  ctx.font = '800 40px Arial, sans-serif'
  ctx.fillText(raid.location || '플로깅 장소', 132, 884)
  ctx.strokeStyle = '#4c8f70'
  ctx.lineWidth = 7
  ctx.beginPath()
  ctx.arc(98, 871, 14, 0, Math.PI * 2)
  ctx.stroke()

  ctx.fillStyle = '#374151'
  ctx.font = '800 38px Arial, sans-serif'
  ctx.fillText(timeLabel, 132, 950)
  ctx.strokeStyle = '#4b86c9'
  ctx.lineWidth = 5
  ctx.strokeRect(82, 920, 30, 30)
  ctx.beginPath()
  ctx.moveTo(82, 930)
  ctx.lineTo(112, 930)
  ctx.stroke()

  const metricY = 1060
  drawMetric(ctx, 76, metricY, 292, raid.participantCount.toLocaleString(), '참여자', '#4f8f70')
  drawMetric(ctx, 394, metricY, 292, raid.targetCount.toLocaleString(), '목표 인원', '#0f172a')
  drawMetric(ctx, 712, metricY, 292, remainingLabel || '모집 중', '남은 시간', '#e89b1d')

  ctx.textAlign = 'center'
  ctx.fillStyle = '#64748b'
  ctx.font = '700 28px Arial, sans-serif'
  ctx.fillText('깨끗한 동네를 위한 작은 실천', CARD_WIDTH / 2, 1252)
  ctx.fillStyle = '#0f6e56'
  ctx.font = '900 34px Arial, sans-serif'
  ctx.fillText('echoturtle', CARD_WIDTH / 2, 1300)

  const blob = await canvasToBlob(canvas)
  return new File([blob], `echoturtle-${raid.raidId}.png`, { type: 'image/png' })
}
