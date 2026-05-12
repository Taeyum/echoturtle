package kr.echoturtle.engagement.api.dto;

import java.util.List;

public record CitizenRaidLocationStatsResponse(
        int totalCount,
        int activeCount,
        int scheduledCount,
        List<RaidResponse.Card> raids,
        List<RaidResponse.Card> hotRaids
) {
}
