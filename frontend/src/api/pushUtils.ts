/**
 * URL-safe Base64 문자열을 Uint8Array로 변환하는 유틸리티.
 *
 * Web Push applicationServerKey는 Uint8Array 형식이어야 하므로
 * VAPID public key 문자열을 이 함수로 변환하여 사용한다.
 *
 * @param base64String URL-safe Base64 인코딩된 VAPID 공개키 문자열
 * @returns applicationServerKey로 사용할 Uint8Array
 */
export function urlBase64ToUint8Array(base64String: string): Uint8Array {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4)
  const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/')
  const rawData = window.atob(base64)
  return Uint8Array.from(rawData, (char) => char.charCodeAt(0))
}
