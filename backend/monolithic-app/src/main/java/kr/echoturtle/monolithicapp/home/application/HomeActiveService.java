package kr.echoturtle.monolithicapp.home.application;

import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.home.domain.motto.MottoPolicy;
import kr.echoturtle.monolithicapp.home.domain.motto.MottoPolicy.MottoContext;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.robotcollection.application.CollectionStatsService;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse;
import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceQueryService;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * 홈 활성 화면 composite 조회 서비스.
 *
 * @since 2026-04-25
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeActiveService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final CollectionStatsService collectionStatsService;
    private final TrashDetectionRepository trashDetectionRepository;
    private final RobotDeviceQueryService robotDeviceQueryService;
    private final MottoPolicy mottoPolicy;
    private final Clock clock;

    /**
     * 홈 활성 화면 v2 composite 응답을 조회한다.
     *
     * <p>스케줄러가 단일 writer로 만료 상태 전이를 담당하므로 GET은 read-only로 expired 필터만 적용한다.</p>
     *
     * @return 홈 활성 화면 composite 응답
     */
    public HomeActiveResponse getActiveComposite() {
        final OffsetDateTime now = OffsetDateTime.now(this.clock);
        final Optional<Raid> activeRaid = this.raidRepository
                .findTopByRaidTypeAndStatusOrderByStartAtDesc(RaidType.OFFICIAL, RaidStatus.ACTIVE)
                .filter(raid -> !raid.isExpiredAt(now));
        final TodayStatsResponse stats = this.collectionStatsService.today();
        final long totalCollected = stats.todayStats().totalCollected();
        final long officialCollectedCount = this.trashDetectionRepository.countOfficialCollectedDetections();
        final long officialParticipantCount = this.participationRepository.countByRaidTypeAndStatusIn(
                RaidType.OFFICIAL, ACTIVE_PARTICIPATION_STATUSES);
        final long participants = activeRaid
                .map(raid -> this.participationRepository.countByRaidIdAndStatusIn(
                        raid.getId(), ACTIVE_PARTICIPATION_STATUSES))
                .orElse(0L);
        final List<HomeActiveResponse.RobotSummary> robots = this.robotDeviceQueryService
                .findActivePositions(activeRaid.map(Raid::getId))
                .stream()
                .map(HomeActiveService::toRobotSummary)
                .toList();
        final String motto = this.mottoPolicy.generate(new MottoContext(
                totalCollected,
                participants,
                LocalDateTime.now(this.clock.withZone(KST))
        ));

        return activeRaid
                .map(raid -> new HomeActiveResponse(
                        true,
                        new HomeActiveResponse.TodayStats(totalCollected, participants),
                        new HomeActiveResponse.CumulativeStats(officialCollectedCount, officialParticipantCount),
                        toActiveRaidSummary(raid, participants),
                        robots,
                        motto))
                .orElseGet(() -> new HomeActiveResponse(
                        false,
                        new HomeActiveResponse.TodayStats(totalCollected, 0L),
                        new HomeActiveResponse.CumulativeStats(officialCollectedCount, officialParticipantCount),
                        null,
                        robots,
                        motto));
    }

    private static HomeActiveResponse.ActiveRaidSummary toActiveRaidSummary(
            final Raid raid,
            final long verifiedParticipants) {
        return new HomeActiveResponse.ActiveRaidSummary(
                raid.getId(),
                raid.getRaidType().name(),
                raid.getTitle(),
                new HomeActiveResponse.Location(raid.getLocationName(), raid.getLocationLat(), raid.getLocationLng()),
                raid.getCapacity(),
                verifiedParticipants,
                raid.getStartAt(),
                raid.getEndAt()
        );
    }

    private static HomeActiveResponse.RobotSummary toRobotSummary(final RobotDeviceResponse response) {
        final RobotDeviceResponse.Location loc = response.location();
        final Double lat = (loc != null) ? loc.latitude() : null;
        final Double lng = (loc != null) ? loc.longitude() : null;
        return new HomeActiveResponse.RobotSummary(
                response.robotCode(),
                response.name(),
                new HomeActiveResponse.Location(null, lat, lng)
        );
    }
}
