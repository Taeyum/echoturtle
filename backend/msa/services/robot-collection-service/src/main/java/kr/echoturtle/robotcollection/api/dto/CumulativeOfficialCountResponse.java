package kr.echoturtle.robotcollection.api.dto;

/**
 * 누적 공식 수거 건수 응답 DTO.
 *
 * <p>OFFICIAL 레이드에 연결된 trash_detection 중 LOST 상태를 제외한 누적 건수를 반환한다.
 * home-service composite 응답({@code cumulativeStats.officialCollectedCount}) 의 원천 데이터로 사용된다.</p>
 *
 * @param officialCollectedCount OFFICIAL 레이드 연결 쓰레기 검출 누적 건수 (LOST 제외)
 * @since 2026-05-17
 */
public record CumulativeOfficialCountResponse(long officialCollectedCount) {
}
