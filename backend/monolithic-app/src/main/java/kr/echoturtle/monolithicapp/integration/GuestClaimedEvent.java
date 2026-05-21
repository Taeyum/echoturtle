package kr.echoturtle.monolithicapp.integration;

import java.time.Instant;
import java.util.UUID;

/**
 * 게스트 쿠키 흡수 감사 기록 이벤트.
 *
 * @param userId    사용자 ID
 * @param claimedAt 흡수 처리 시각
 * @since 2026-04-25
 */
public record GuestClaimedEvent(UUID userId, Instant claimedAt) {
}
