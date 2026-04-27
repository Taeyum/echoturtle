/**
 * Feature flag 모듈.
 *
 * 백엔드 미구현 또는 protocol 불일치 영역을 임시 격리하기 위해 사용한다.
 * 모든 플래그의 기본값은 false 이며, 환경 변수로 명시적으로 'true' 를 지정한 경우에만
 * 해당 영역의 실제 호출/연결이 활성화된다.
 *
 * 운영/스테이지 환경에서 백엔드가 해당 영역을 지원하기 시작하면 환경 변수만 켜서
 * 코드 변경 없이 활성화할 수 있다.
 */
export const FEATURES = {
  /** 알림(notification) 조회/삭제 등 알림 도메인 호출 활성화 여부 */
  notifications: import.meta.env.VITE_ENABLE_NOTIFICATIONS === 'true',
  /** 푸시 구독 등록/해제 호출 활성화 여부 */
  push: import.meta.env.VITE_ENABLE_PUSH === 'true',
  /** Turtle 실시간 socket(robot move/trash collected) 연결 활성화 여부 */
  turtleRealtime: import.meta.env.VITE_ENABLE_TURTLE_REALTIME === 'true',
  /** HEIC/HEIF 이미지 업로드 입력 허용 여부 */
  heicUpload: import.meta.env.VITE_ENABLE_HEIC_UPLOAD === 'true',
  /** 사진 thumbnail URL 분리 사용 여부 (false 시 imageUrl 로 fallback) */
  photoThumbnail: import.meta.env.VITE_ENABLE_PHOTO_THUMBNAIL === 'true',
} as const

export type FeatureFlag = keyof typeof FEATURES
