package kr.echoturtle.engagement.api.dto;

import java.util.List;

/**
 * 시민 레이드 위치 통계 응답 DTO.
 *
 * <p>활성/예정 레이드 전체 목록과 참여자 수 기준 Hot 레이드를 포함한다.</p>
 *
 * @param totalCount     전체 가시 레이드 수
 * @param activeCount    ACTIVE 레이드 수
 * @param scheduledCount SCHEDULED 레이드 수
 * @param raids          가시 레이드 통합 응답 목록
 * @param hotRaids       참여자 수 기준 상위 Hot 레이드 목록
 * @since 2026-05-17
 */
public record CitizenRaidLocationStatsResponse(
        int totalCount,
        int activeCount,
        int scheduledCount,
        List<UnifiedRaidResponse> raids,
        List<UnifiedRaidResponse> hotRaids
) {
}
