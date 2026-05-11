package kr.echoturtle.notification.api.dto;

/**
 * 읽지 않은 알림 수 응답 DTO.
 *
 * @param count 읽지 않은 알림 수
 * @since 2026-05-10
 */
public record UnreadCountResponse(long count) {}
