package kr.echoturtle.monolithicapp.user.dto;

/**
 * 사용자 알림 수신 설정 갱신 요청.
 *
 * <p>프런트 (frontend/src/api/user.ts) 가 PATCH 본문으로 전달하는 3 개 boolean 필드.
 * 정식 알림 도메인 구현 전 stub 단계에서는 검증만 수행하고 영속 처리하지 않는다.</p>
 *
 * @param raidStart     레이드 시작 알림 수신 여부
 * @param pointsEarned  포인트 획득 알림 수신 여부
 * @param raidEnd       레이드 종료 알림 수신 여부
 * @since 2026-04-27
 */
public record NotificationSettingsUpdateRequest(
        boolean raidStart,
        boolean pointsEarned,
        boolean raidEnd) {}
