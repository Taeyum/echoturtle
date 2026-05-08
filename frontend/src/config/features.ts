function envTrue(value: string | undefined) {
  return value === 'true'
}

const push = envTrue(import.meta.env.VITE_ENABLE_PUSH)

export const FEATURES = {
  /** 알림(notification) 조회/삭제 등 알림 도메인 호출 활성화 여부 */
  notifications: envTrue(import.meta.env.VITE_ENABLE_NOTIFICATIONS),
  /** 레이드 시작 알림 이벤트 노출 여부 */
  raidStartNotification: envTrue(import.meta.env.VITE_FEATURE_RAID_START_NOTIFICATION),
  /** Web Push UI와 구독 흐름 활성화 여부 */
  webPush: push,
  /** 푸시 구독 등록/해제 API 호출 활성화 여부 */
  pushSubscriptionApi: push,
  /** Turtle 실시간 socket(robot move/trash collected) 연결 활성화 여부 */
  turtleRealtime: envTrue(import.meta.env.VITE_ENABLE_TURTLE_REALTIME),
  /** HEIC/HEIF 이미지 업로드 입력 허용 여부 */
  heicUpload: envTrue(import.meta.env.VITE_ENABLE_HEIC_UPLOAD),
  /** 사진 thumbnail URL 분리 사용 여부 (false 시 imageUrl 로 fallback) */
  photoThumbnail: envTrue(import.meta.env.VITE_ENABLE_PHOTO_THUMBNAIL),
} as const

export type FeatureFlag = keyof typeof FEATURES

/** Web Push VAPID 공개키. applicationServerKey 변환 시 urlBase64ToUint8Array 사용 필요 */
export const VAPID_PUBLIC_KEY: string = import.meta.env.VITE_VAPID_PUBLIC_KEY ?? ''
