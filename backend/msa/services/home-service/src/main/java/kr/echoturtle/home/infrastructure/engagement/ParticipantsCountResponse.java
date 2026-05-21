package kr.echoturtle.home.infrastructure.engagement;

import java.util.UUID;

/**
 * engagement-service {@code GET /api/v1/raids/{raidId}/participants-count} 응답 DTO.
 *
 * <p>engagement-service 의 {@code RaidParticipantsCountResponse} contract 를 공유한다.</p>
 *
 * @param raidId 레이드 UUID
 * @param count  활성 참여자 수 (APPLIED + VERIFIED + COMPLETED 합산)
 * @since 2026-05-18
 */
public record ParticipantsCountResponse(UUID raidId, long count) {
}
