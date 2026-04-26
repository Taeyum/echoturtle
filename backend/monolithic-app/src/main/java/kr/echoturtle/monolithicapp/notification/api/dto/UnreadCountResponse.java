package kr.echoturtle.monolithicapp.notification.api.dto;

/**
 * 읽지 않은 알림 수 응답 DTO.
 *
 * <p>stub 단계에서는 항상 {@code count: 0}을 반환하며,
 * 정식 도메인 구현 시 실제 읽지 않은 알림 수로 교체한다.</p>
 *
 * @param count 읽지 않은 알림 수
 * @since 2026-04-27
 */
public record UnreadCountResponse(int count) {
}
