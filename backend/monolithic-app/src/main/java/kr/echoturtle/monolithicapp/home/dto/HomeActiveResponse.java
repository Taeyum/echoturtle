package kr.echoturtle.monolithicapp.home.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 홈 활성 화면 composite 응답 DTO.
 *
 * @param hasActiveRaid 활성 공식 레이드 존재 여부
 * @param todayStats    오늘 수거/참여 요약
 * @param activeRaid    활성 공식 레이드 요약 (없으면 null)
 * @param robots        활성 로봇 위치 요약
 * @param mottoMessage  홈 화면 문구
 * @since 2026-04-25
 */
public record HomeActiveResponse(
        boolean hasActiveRaid,
        TodayStats todayStats,
        ActiveRaidSummary activeRaid,
        List<RobotSummary> robots,
        String mottoMessage
) {

    public record TodayStats(long totalCollected, long totalParticipants) {
    }

    public record ActiveRaidSummary(
            UUID raidId,
            String type,
            String title,
            String locationName,
            Double locationLat,
            Double locationLng,
            Integer capacity,
            long verifiedParticipants,
            OffsetDateTime startAt,
            OffsetDateTime endAt
    ) {
    }

    public record RobotSummary(String robotCode, String name, Double latitude, Double longitude) {
    }
}
