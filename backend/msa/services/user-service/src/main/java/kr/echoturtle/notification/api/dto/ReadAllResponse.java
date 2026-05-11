package kr.echoturtle.notification.api.dto;

/**
 * 일괄 읽음 처리 API 응답 DTO.
 *
 * <p>monolith contract와 동일한 응답 구조를 유지한다.</p>
 *
 * @param updated 본 호출로 새로 읽음 처리된 알림 수 (모두 읽은 상태라면 0)
 * @since 2026-05-10
 */
public record ReadAllResponse(int updated) {}
