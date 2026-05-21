package kr.echoturtle.robotcollection.infrastructure.engagement.dto;

/**
 * engagement-service 활성 레이드 수 조회 응답 DTO.
 *
 * <p>engagement-service {@code GET /api/v1/raids/active-count?type={type}} 응답 body와
 * 동일한 contract를 공유한다.</p>
 *
 * @param raidType 레이드 유형 (예: OFFICIAL)
 * @param count    활성 레이드 수 (0 이상)
 * @since 2026-05-16
 */
public record RaidActiveCountClientResponse(String raidType, int count) {
}
