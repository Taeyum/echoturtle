declare global {
  interface Window {
    kakao: any
  }
}

const KAKAO_APP_KEY = import.meta.env.VITE_KAKAO_MAP_KEY as string | undefined

let _promise: Promise<void> | null = null

export function isKakaoKeySet() {
  return !!KAKAO_APP_KEY && KAKAO_APP_KEY !== '여기에_JavaScript_앱키_입력'
}

// visualization 라이브러리 포함 — MapSection·HeatmapSection 공용
export function loadKakaoMapSDK(): Promise<void> {
  if (_promise) return _promise
  _promise = new Promise((resolve, reject) => {
    if (!isKakaoKeySet()) { reject(new Error('VITE_KAKAO_MAP_KEY not set')); return }
    if (window.kakao?.maps) { resolve(); return }
    const script = document.createElement('script')
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${KAKAO_APP_KEY}&autoload=false&libraries=visualization,services`
    script.onload = () => window.kakao.maps.load(resolve)
    script.onerror = () => { _promise = null; reject(new Error('SDK load failed')) }
    document.head.appendChild(script)
  })
  return _promise
}
