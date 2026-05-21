package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.RaidType;

/**
 * 유형별 활성 레이드 수 조회 응답 DTO.
 *
 * <p>robot-collection-service 의 {@code today-stats.activeRaids} 집계에서
 * {@code GET /api/v1/raids/active-count?type=OFFICIAL} downstream 조회 결과로 사용된다.
 * {@code endAt IS NULL OR endAt > now} 필터를 적용하여 만료 레이드를 제외한 정확한 수를 반환한다.</p>
 *
 * @param raidType 집계 대상 레이드 유형
 * @param count    만료되지 않은 활성 레이드 수
 * @since 2026-05-16
 */
public record ActiveRaidCountResponse(RaidType raidType, int count) {
}
