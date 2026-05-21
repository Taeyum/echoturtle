package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.CollectionByType;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Heatmap;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Location;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Summary;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.UncollectedMetric;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.UncollectedStatus;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LiveStatsResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.TrashTypeCountView;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * 완료된 official 레이드의 상세 read 응답을 조립하는 쿼리 서비스.
 *
 * <p>raid 기본 정보, 참여자 통계를 단일 read service 로 제공한다.
 * Phase 1 에서는 iot/robotcollection 도메인 미연동으로 collectionByType 과 heatmap 은
 * 빈 목록으로 반환한다.</p>
 *
 * <p>photo-service 미연동으로 collectionByType 의 photoCount=0, photosEndpoint=null 로 반환한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OfficialRecordQueryService {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;
    private final RobotCollectionLiveTrashPort robotCollectionLiveTrashPort;

    /**
     * 완료된 official 레이드의 상세 응답을 조회한다.
     *
     * <p>raid 의 scheduledAt/startAt/endAt 은 DB 에 {@link java.time.OffsetDateTime} 으로 저장되며
     * 응답 contract 는 {@link java.time.Instant} 이라 {@code OffsetDateTime#toInstant()} 로 변환한다.
     * timezone 정보는 손실되며 절대 시각만 유지된다 — DB 저장 시 UTC 정규화를 가정하므로 정상 흐름.</p>
     *
     * @param raidId 조회할 레이드 ID
     * @return official 레이드 상세 응답
     * @throws BusinessException 레이드가 존재하지 않거나 official·COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    public OfficialRecordDetailResponse findOfficialDetail(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        final Raid raid = this.raidRepository.findById(raidId)
                .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
                .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final long participantCount = this.participationRepository
                .countByRaidIdAndStatusIn(raidId, ACTIVE_PARTICIPATION_STATUSES);

        final Location location = buildLocation(raid);

        final LiveStatsResult liveStats = this.robotCollectionLiveTrashPort.fetchLiveStats(raidId);
        final long collectedCount;
        final List<CollectionByType> collectionByType;
        if (liveStats instanceof LiveStatsResult.Ok ok) {
            collectedCount = ok.totalCount();
            collectionByType = toCollectionByType(raidId, ok.collectionByType(), ok.totalCount());
        } else {
            collectedCount = 0L;
            collectionByType = List.of();
        }

        final Summary summary = new Summary(
                participantCount,
                collectedCount,
                new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)
        );

        return new OfficialRecordDetailResponse(
                raid.getId(),
                raid.getRaidType(),
                raid.getStatus(),
                raid.getTitle(),
                raid.getDescription(),
                location,
                raid.getScheduledAt().toInstant(),
                raid.getStartAt() != null ? raid.getStartAt().toInstant() : null,
                raid.getEndAt() != null ? raid.getEndAt().toInstant() : null,
                summary,
                new Heatmap(List.of()),
                collectionByType
        );
    }

    private static List<CollectionByType> toCollectionByType(
            final UUID raidId, final List<TrashTypeCountView> views, final long totalCount) {
        return views.stream()
                .map(v -> toCollectionByType(raidId, v, totalCount))
                .filter(Objects::nonNull)
                .toList();
    }

    private static CollectionByType toCollectionByType(
            final UUID raidId, final TrashTypeCountView view, final long totalCount) {
        final TrashReportType reportType = resolveReportType(view.className());
        if (reportType == null) {
            return null;
        }
        final double percent = totalCount > 0
                ? Math.round(view.count() * 1000.0 / totalCount) / 10.0
                : 0.0;
        final String photosEndpoint = String.format(
                "/api/v1/raid-records/official/%s/trash-photos?trashType=%s",
                raidId, reportType.name());
        return new CollectionByType(
                reportType,
                reportType.label(),
                view.count(),
                percent,
                view.count(),
                photosEndpoint
        );
    }

    private static TrashReportType resolveReportType(final String className) {
        if (className == null) {
            return null;
        }
        try {
            return TrashReportType.valueOf(className.toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            log.warn("알 수 없는 className → TrashReportType 매핑 실패 — skip: className={}", className);
            return null;
        }
    }

    private static Location buildLocation(final Raid raid) {
        if (raid.getLocationName() != null
                && raid.getLocationLat() != null
                && raid.getLocationLng() != null) {
            return new Location(raid.getLocationName(), raid.getLocationLat(), raid.getLocationLng());
        }
        return null;
    }
}
