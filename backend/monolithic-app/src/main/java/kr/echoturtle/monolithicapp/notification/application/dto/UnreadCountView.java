package kr.echoturtle.monolithicapp.notification.application.dto;

/**
 * 읽지 않은 알림 수 응답 DTO.
 *
 * @param count 읽지 않은 알림 수
 * @since 2026-04-28
 */
public record UnreadCountView(long count) {
}
