package kr.echoturtle.monolithicapp.engagement.dto;

import java.util.List;

public record CitizenRaidLocationStatsResponse(
        int totalCount,
        int activeCount,
        int scheduledCount,
        List<RaidResponse> raids,
        List<RaidResponse> hotRaids
) {
}
