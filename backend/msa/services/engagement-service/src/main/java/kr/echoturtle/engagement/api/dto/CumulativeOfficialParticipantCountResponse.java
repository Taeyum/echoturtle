package kr.echoturtle.engagement.api.dto;

/**
 * 공식 레이드 누적 참여자 수 응답 DTO.
 *
 * <p>home-service 의 {@code cumulativeStats.officialParticipantCount} 필드를 채우기 위해
 * engagement-service {@code GET /api/v1/participations/cumulative/official-count} 가 반환한다.</p>
 *
 * <p>OFFICIAL 레이드에 APPLIED/VERIFIED/COMPLETED 상태로 참여한 누적 건수를 포함한다.
 * 인증 없이 호출 가능한 공개 read endpoint 로 제공된다.</p>
 *
 * @param officialParticipantCount 공식 레이드 누적 참여자 수 (CANCELLED 제외)
 * @since 2026-05-19
 */
public record CumulativeOfficialParticipantCountResponse(long officialParticipantCount) {
}
