package kr.echoturtle.monolithicapp.engagement.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.CollectionByType;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Heatmap;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.HeatmapTile;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Location;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Summary;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.UncollectedMetric;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.UncollectedStatus;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.robotcollection.application.TrashTypeMapper;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 완료된 official 레이드의 상세 read 응답을 조립한다.
 *
 * <p>raid 기본 정보, 참여자·수거 통계, 종류별 수거 수량, 공식 heatmap tile 을 단일 read transaction 으로 묶어 반환한다.
 * Phase 1 에서는 종류별 사진 metadata 가 아직 없으므로 collectionByType 의 photoCount=0, photosEndpoint=null 로 고정한다.
 *
 * @since 2026-05-08
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class RaidRecordQueryService {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
        ParticipationStatus.APPLIED,
        ParticipationStatus.VERIFIED,
        ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final HeatmapRepository heatmapRepository;
    private final CollectionEventRepository collectionEventRepository;

    /**
     * 완료된 official 레이드의 상세 응답을 조회한다.
     *
     * <p>raid 의 {@code scheduledAt}/{@code startAt}/{@code endAt} 은 DB 에 {@link java.time.OffsetDateTime} 으로 저장되어 있고
     * 응답 contract 는 {@link java.time.Instant} 이라 {@code OffsetDateTime#toInstant()} 로 변환한다.
     * 이때 timezone 정보는 손실되며 절대 시각만 유지된다 — DB 저장 시 UTC 정규화를 가정하므로 정상 흐름.
     *
     * @param raidId 조회할 레이드 ID
     * @return raid 상세 read 응답
     * @throws BusinessException 레이드가 존재하지 않거나 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-08
     */
    public OfficialRecordDetailResponse findOfficialDetail(final UUID raidId) {
        final Raid raid = this.raidRepository.findById(raidId)
            .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
            .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
            .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final long participantCount = this.participationRepository
            .countByRaidIdAndStatusIn(raidId, ACTIVE_PARTICIPATION_STATUSES);
        final long collectedCount = this.collectionEventRepository.sumCountByRaidId(raidId);
        final List<CollectionByType> collectionByType = this.buildCollectionByType(raidId, collectedCount);
        final Heatmap heatmap = this.buildHeatmap(raidId);
        final Location location = (raid.getLocationName() != null
            && raid.getLocationLat() != null
            && raid.getLocationLng() != null)
            ? new Location(raid.getLocationName(), raid.getLocationLat(), raid.getLocationLng())
            : null;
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
            heatmap,
            collectionByType
        );
    }

    /**
     * 완료된 official 레이드의 존재만을 검증한다 — 응답 조립 없이 fail-fast 검증용.
     *
     * <p>{@link #findOfficialDetail(UUID)} 와 동일한 raid 유효성 규칙을 적용하지만 응답 조립 비용을 들이지 않는다.
     * 종류별 사진 endpoint 같이 본 응답이 필요 없는 경로에서 호출한다.
     *
     * @param raidId 검증할 레이드 ID
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-08
     */
    public void validateOfficialCompleted(final UUID raidId) {
        this.raidRepository.findById(raidId)
            .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
            .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
            .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
    }

    /**
     * 종류별 수거 수량 응답을 조립한다. {@code TrashType} 6종 중 9종 reporting 으로 매핑되는 항목만 포함한다.
     *
     * <p><b>Phase 1 한계</b>: 데이터 출처가 {@code robot_collection_event.trash_type} ({@link TrashType} 6종) 이므로
     * 9종 중 응답에 등장할 수 있는 항목은 {@code PLASTIC_BOTTLE}, {@code CAN}, {@code PAPER}, {@code GLASS_BOTTLE}
     * 4종이다. {@code CIGARETTE}, {@code BOTTLE_CAP}, {@code PLASTIC_BAG}, {@code PLASTIC_CONTAINER},
     * {@code STYROFOAM} 5종은 본 사이클 데이터 흐름상 영구히 등장하지 않는다. Phase 2 에서 IoT
     * {@code trash_detection} 을 raid 단위로 그룹화하는 pipeline 도입 후 9종 모두 노출 가능해진다.
     *
     * @param raidId 조회할 레이드 ID
     * @param total 전체 수거 합계 (percent 분모)
     * @return 매핑된 종류별 수거 수량 응답 목록
     */
    private List<CollectionByType> buildCollectionByType(final UUID raidId, final long total) {
        final List<Object[]> aggregates = this.collectionEventRepository.aggregateByRaidTrashType(raidId);
        if (aggregates.isEmpty()) {
            return List.of();
        }
        return aggregates.stream()
            .map(row -> resolveAggregateRow(row, total))
            .filter(Optional::isPresent)
            .map(Optional::get)
            .toList();
    }

    private static Optional<CollectionByType> resolveAggregateRow(final Object[] row, final long total) {
        final String trashTypeName = (String) row[0];
        final long count = ((Number) row[1]).longValue();
        final TrashType trashType;
        try {
            trashType = TrashType.valueOf(trashTypeName);
        } catch (final IllegalArgumentException ex) {
            return Optional.empty();
        }
        return TrashTypeMapper.fromTrashType(trashType)
            .map(reportType -> new CollectionByType(
                reportType,
                reportType.label(),
                count,
                calculatePercent(count, total),
                0L,
                null
            ));
    }

    private static double calculatePercent(final long count, final long total) {
        if (total <= 0L) {
            return 0.0d;
        }
        return BigDecimal.valueOf(count)
            .multiply(BigDecimal.valueOf(100L))
            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
            .doubleValue();
    }

    /**
     * raid 의 heatmap 응답을 조립한다. tileId 단위로 모든 날짜·종류 count 를 합산하여 raw count 만 노출한다.
     *
     * <p><b>Invariant</b>: 같은 {@code tileId} 의 모든 row 는 동일한 좌표 ({@code tileLat}, {@code tileLng}) 를 가진다고 가정한다.
     * heatmap row 는 {@code (raidId, date, tileId, trashType)} 단위로 적재되므로 같은 tileId 의 좌표는 IoT detection 발생 시점·종류와 무관하게 일정해야 한다.
     * 본 invariant 가 깨지면 응답 좌표는 첫 row 의 값을 따른다.
     *
     * @param raidId 조회할 레이드 ID
     * @return tileId 단위 합산된 heatmap 응답
     */
    private Heatmap buildHeatmap(final UUID raidId) {
        final var tiles = this.heatmapRepository.findByIdRaidId(raidId);
        if (tiles.isEmpty()) {
            return new Heatmap(List.of());
        }
        final Map<String, long[]> aggregated = new HashMap<>();
        final Map<String, double[]> coords = new HashMap<>();
        for (final var tile : tiles) {
            final String tileId = tile.getId().getTileId();
            aggregated.computeIfAbsent(tileId, k -> new long[]{0L})[0] += tile.getCount();
            coords.putIfAbsent(tileId, new double[]{tile.getTileLat(), tile.getTileLng()});
        }
        final List<HeatmapTile> result = new ArrayList<>(aggregated.size());
        for (final Map.Entry<String, long[]> entry : aggregated.entrySet()) {
            final String tileId = entry.getKey();
            final long count = entry.getValue()[0];
            final double[] coord = coords.get(tileId);
            result.add(new HeatmapTile(tileId, coord[0], coord[1], count));
        }
        return new Heatmap(List.copyOf(result));
    }
}
