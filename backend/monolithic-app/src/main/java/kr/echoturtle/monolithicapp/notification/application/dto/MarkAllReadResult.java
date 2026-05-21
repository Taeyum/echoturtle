package kr.echoturtle.monolithicapp.notification.application.dto;

/**
 * 일괄 읽음 처리 결과 DTO.
 *
 * @param updated 읽음 처리된 총 알림 수
 * @since 2026-04-28
 */
public record MarkAllReadResult(int updated) {
}
