const STORAGE_KEY = 'echo-turtle.device-id'

/** localStorage 에 영구 저장되는 디바이스 식별자. 첫 호출 시 randomUUID 로 생성. */
export function getOrCreateDeviceId(): string {
  if (typeof window === 'undefined' || !window.localStorage) {
    return 'unknown-device'
  }
  let id = window.localStorage.getItem(STORAGE_KEY)
  if (!id) {
    id = crypto.randomUUID()
    window.localStorage.setItem(STORAGE_KEY, id)
  }
  return id
}
