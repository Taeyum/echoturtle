declare global {
  interface Window {
    kakao: any
  }
}

const KAKAO_APP_KEY = import.meta.env.VITE_KAKAO_MAP_KEY as string | undefined

let _servicesPromise: Promise<void> | null = null
let _visualizationPromise: Promise<void> | null = null
let _basicPromise: Promise<void> | null = null

export function isKakaoKeySet() {
  return !!KAKAO_APP_KEY && KAKAO_APP_KEY !== '여기에_JavaScript_앱키_입력'
}

function loadSDK(libraries: string): Promise<void> {
  return new Promise((resolve, reject) => {
    if (!isKakaoKeySet()) { reject(new Error('VITE_KAKAO_MAP_KEY not set')); return }
    if (window.kakao?.maps?.Map && !libraries) {
      resolve()
      return
    }
    const script = document.createElement('script')
    const libraryParam = libraries ? `&libraries=${libraries}` : ''
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${KAKAO_APP_KEY}&autoload=false${libraryParam}`
    script.onload = () => window.kakao.maps.load(resolve)
    script.onerror = () => reject(new Error('SDK load failed'))
    document.head.appendChild(script)
  })
}

export function loadKakaoBasicMap(): Promise<void> {
  if (_basicPromise) return _basicPromise
  if (window.kakao?.maps?.Map && window.kakao?.maps?.services) return (_basicPromise = Promise.resolve())
  _basicPromise = loadSDK('services').catch((err) => {
    _basicPromise = null
    console.error('[KakaoMap] basic SDK load failed:', err)
    throw err
  })
  return _basicPromise
}

/** Places 검색용 — services 라이브러리만 로드 */
export function loadKakaoMapSDK(): Promise<void> {
  if (_servicesPromise) return _servicesPromise
  if (window.kakao?.maps?.services) return (_servicesPromise = Promise.resolve())
  _servicesPromise = loadSDK('services').catch((err) => {
    _servicesPromise = null
    console.error('[KakaoMap] services SDK 로드 실패:', err)
    throw err
  })
  return _servicesPromise
}

/** 히트맵용 — visualization 라이브러리 로드 */
export function loadKakaoVisualization(): Promise<void> {
  if (_visualizationPromise) return _visualizationPromise
  if (window.kakao?.maps?.visualization) return (_visualizationPromise = Promise.resolve())
  _visualizationPromise = loadSDK('visualization').catch((err) => {
    _visualizationPromise = null
    console.error('[KakaoMap] visualization SDK 로드 실패:', err)
    throw err
  })
  return _visualizationPromise
}
