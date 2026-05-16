package kr.echoturtle.home.infrastructure.robotcollection;

/**
 * robot-collection-service 누적 공식 수거 건수 응답 DTO.
 *
 * <p>robot-collection-service {@code GET /api/v1/collections/cumulative/official-count}
 * 응답 body 와 동일한 contract 를 공유한다.</p>
 *
 * @param officialCollectedCount OFFICIAL 레이드 연결 쓰레기 검출 누적 건수 (LOST 제외, 0 이상)
 * @since 2026-05-17
 */
public record CumulativeOfficialCountResponse(long officialCollectedCount) {
}
