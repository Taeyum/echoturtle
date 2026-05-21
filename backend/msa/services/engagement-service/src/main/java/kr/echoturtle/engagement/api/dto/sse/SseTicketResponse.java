package kr.echoturtle.engagement.api.dto.sse;

import java.time.Instant;
import java.util.UUID;

/**
 * SSE ticket 발급 응답 DTO.
 *
 * <p>클라이언트는 {@code expiresAt}을 기준으로 ticket 재발급 여부를 판단한다.
 * {@code Instant}는 Jackson에 의해 ISO 8601 문자열로 직렬화된다.
 * {@code ttlSeconds}는 클라이언트가 재발급 타이머를 설정하는 데 사용한다.</p>
 *
 * @param ticket     opaque ticket (UUID 문자열, 1회 소비 후 즉시 폐기)
 * @param raidId     구독 대상 raid ID (발급 요청 시 전달한 raidId 그대로 반영)
 * @param expiresAt  ticket 만료 시각 (Instant, ISO 8601 직렬화)
 * @param ttlSeconds ticket 유효 기간(초) (클라이언트 타이머 설정용)
 * @since 2026-05
 */
public record SseTicketResponse(
        String ticket,
        UUID raidId,
        Instant expiresAt,
        long ttlSeconds
) {
}
