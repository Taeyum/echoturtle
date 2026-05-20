package kr.echoturtle.home.infrastructure.engagement;

/**
 * engagement-service {@code GET /api/v1/participations/cumulative/official-count} 응답 DTO.
 *
 * <p>engagement-service 의 {@code CumulativeOfficialParticipantCountResponse} contract 를 공유한다.</p>
 *
 * @param officialParticipantCount 공식 레이드 누적 참여자 수 (CANCELLED 제외)
 * @since 2026-05-19
 */
public record CumulativeOfficialParticipantCountResponse(long officialParticipantCount) {
}
