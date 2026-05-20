package kr.echoturtle.home.application;

import kr.echoturtle.home.dto.HomeActiveResponse;
import kr.echoturtle.home.infrastructure.engagement.ActiveRaidClient;
import kr.echoturtle.home.infrastructure.engagement.ActiveRaidResponse;
import kr.echoturtle.home.infrastructure.engagement.CumulativeOfficialParticipantCountClient;
import kr.echoturtle.home.infrastructure.engagement.ParticipantsCountClient;
import kr.echoturtle.home.infrastructure.robotcollection.CumulativeOfficialCountClient;
import kr.echoturtle.home.infrastructure.robotcollection.TodayStatsClient;
import kr.echoturtle.home.infrastructure.robotdevice.ActivePositionItem;
import kr.echoturtle.home.infrastructure.robotdevice.ActivePositionsClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 홈 활성 화면 composite 응답을 조합하는 BFF 서비스.
 *
 * <p>engagement-service, robot-collection-service, robot-device-service 를 동기 호출하여
 * {@link HomeActiveResponse} 를 생성한다. 각 downstream 호출은 Resilience4j CircuitBreaker 로
 * 보호되어 개별 서비스 장애가 composite 응답 전체 실패로 전파되지 않는다.</p>
 *
 * <p>direct DB read 금지 — home-service 는 자체 DB 스키마를 소유하지 않는다.
 * 모든 데이터는 downstream service 호출을 통해 수집한다.</p>
 *
 * @since 2026-05-18
 */
@Service
@RequiredArgsConstructor
public class HomeActiveService {

    private final ActiveRaidClient activeRaidClient;
    private final ParticipantsCountClient participantsCountClient;
    private final TodayStatsClient todayStatsClient;
    private final CumulativeOfficialCountClient cumulativeOfficialCountClient;
    private final CumulativeOfficialParticipantCountClient cumulativeOfficialParticipantCountClient;
    private final ActivePositionsClient activePositionsClient;

    /**
     * 홈 활성 화면 composite 응답을 조회한다.
     *
     * <p>downstream 장애는 개별 fallback 으로 처리되며, 해당 필드만 기본값(null/0/빈 목록)으로 채운다.
     * composite 응답 전체는 항상 200 으로 반환된다.</p>
     *
     * @return 홈 활성 화면 composite 응답
     * @since 2026-05-18
     */
    public HomeActiveResponse getActiveComposite() {
        final Optional<ActiveRaidResponse> activeRaid = this.activeRaidClient.findActiveOfficialRaid();
        final long totalCollected = this.todayStatsClient.getTotalCollectedToday();
        final long officialCollectedCount = this.cumulativeOfficialCountClient.count();
        final long officialParticipantCount = this.cumulativeOfficialParticipantCountClient.count();

        final long participants = activeRaid
                .map(raid -> this.participantsCountClient.countParticipants(raid.raidId()))
                .orElse(0L);

        final UUID raidIdForRobots = activeRaid.map(ActiveRaidResponse::raidId).orElse(null);
        final List<ActivePositionItem> activePositions =
                this.activePositionsClient.findActivePositions(raidIdForRobots);
        final List<HomeActiveResponse.RobotSummary> robots = activePositions.stream()
                .map(HomeActiveService::toRobotSummary)
                .toList();

        return activeRaid
                .map(raid -> new HomeActiveResponse(
                        true,
                        new HomeActiveResponse.TodayStats(totalCollected, participants),
                        new HomeActiveResponse.CumulativeStats(officialCollectedCount, officialParticipantCount),
                        toActiveRaidSummary(raid, participants),
                        robots,
                        ""))
                .orElseGet(() -> new HomeActiveResponse(
                        false,
                        new HomeActiveResponse.TodayStats(totalCollected, 0L),
                        new HomeActiveResponse.CumulativeStats(officialCollectedCount, officialParticipantCount),
                        null,
                        robots,
                        ""));
    }

    private static HomeActiveResponse.ActiveRaidSummary toActiveRaidSummary(
            final ActiveRaidResponse raid,
            final long verifiedParticipants) {
        final ActiveRaidResponse.Location loc = raid.location();
        final HomeActiveResponse.Location location = (loc != null)
                ? new HomeActiveResponse.Location(loc.name(), loc.lat(), loc.lng())
                : new HomeActiveResponse.Location(null, null, null);
        return new HomeActiveResponse.ActiveRaidSummary(
                raid.raidId(),
                raid.raidType(),
                raid.title(),
                location,
                raid.capacity(),
                verifiedParticipants,
                raid.startAt(),
                raid.endAt()
        );
    }

    private static HomeActiveResponse.RobotSummary toRobotSummary(final ActivePositionItem item) {
        final ActivePositionItem.Location loc = item.location();
        final HomeActiveResponse.Location location = (loc != null)
                ? new HomeActiveResponse.Location(null, loc.latitude(), loc.longitude())
                : new HomeActiveResponse.Location(null, null, null);
        return new HomeActiveResponse.RobotSummary(item.robotCode(), item.name(), location);
    }
}
