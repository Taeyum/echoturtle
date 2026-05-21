package kr.echoturtle.monolithicapp.engagement.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort.RecordTrashPhotoPage;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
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
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.iot.application.TrashClassMapper;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 완료된 official 레이드의 상세 read 응답을 조립한다.
 *
 * <p>raid 기본 정보, 참여자·수거 통계, 종류별 detection 수량, 공식 heatmap tile,
 * 종류별 사진 cursor pagination 을 단일 read service 로 제공한다.
 *
 * @since 2026-05-08
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class RaidRecordQueryService {

    private static final String PHOTOS_ENDPOINT_PREFIX = "/api/v1/raid-records/official/";
    private static final String PHOTOS_ENDPOINT_SUFFIX = "/trash-photos?trashType=";

    /** {@code RecordTrashPhotoView#visibility} 가 RAID_ONLY 인 항목을 식별하는 wire string. */
    private static final String RAID_ONLY_VISIBILITY = "RAID_ONLY";

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
        ParticipationStatus.APPLIED,
        ParticipationStatus.VERIFIED,
        ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final HeatmapRepository heatmapRepository;
    private final CollectionEventRepository collectionEventRepository;
    private final TrashDetectionRepository trashDetectionRepository;
    private final RecordPhotoQueryPort recordPhotoQueryPort;

    /**
     * 완료된 official 레이드의 상세 응답을 조회한다.
     *
     * <p>raid 의 {@code scheduledAt}/{@code startAt}/{@code endAt} 은 DB 에 {@link java.time.OffsetDateTime} 으로 저장되어 있고
     * 응답 contract 는 {@link java.time.Instant} 이라 {@code OffsetDateTime#toInstant()} 로 변환한다.
     * 이때 timezone 정보는 손실되며 절대 시각만 유지된다 — DB 저장 시 UTC 정규화를 가정하므로 정상 흐름.</p>
     *
     * <p>collectionByType 의 photoCount 는 {@link RecordPhotoQueryPort#count} 로,
     * photosEndpoint 는 절대 path 로 채운다.</p>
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
        final List<CollectionByType> collectionByType = this.buildCollectionByType(raidId);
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
     * 완료된 official 레이드의 종류별 사진 cursor pagination 응답을 조회한다.
     *
     * <p>raid 유효성을 사전 검증한 뒤 {@link RecordPhotoQueryPort#query} 를 호출하고
     * 결과를 {@link RecordTrashPhotoCursorResponse} 로 매핑한다.</p>
     *
     * <p>visibility 가 {@code RAID_ONLY} 인 사진은 응답 list 에서 제거한다 — 다음 호출자만 모두 통과한다:
     * {@code ADMIN}/{@code SUPER_ADMIN} 역할, raid 호스트, active participation 보유자.
     * 그 외 (anonymous + 비참여자 일반 user) 는 RAID_ONLY 항목이 응답에서 제거된다.
     * cursor pagination 의 {@code hasNext}·{@code nextCursor} 는 port 의 결과를 그대로 유지하며
     * filtering 후 페이지 내 항목 수가 줄어들 수 있다 — 옵션 A 정책 (응답 list 에서 제거).</p>
     *
     * @param raidId        레이드 ID
     * @param trashType     사진 종류
     * @param cursor        마지막 link ID (UUIDv7 String). null 이면 첫 페이지
     * @param size          페이지 크기 (1..50)
     * @param requesterId   요청자 사용자 ID (anonymous 면 null)
     * @param requesterRole 요청자 역할 (anonymous 면 null)
     * @return 종류별 사진 cursor pagination 응답
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-09
     */
    public RecordTrashPhotoCursorResponse findOfficialTrashPhotos(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size,
            @Nullable final UUID requesterId,
            @Nullable final String requesterRole
    ) {
        Objects.requireNonNull(raidId);
        Objects.requireNonNull(trashType);
        final Raid raid = this.raidRepository.findById(raidId)
            .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
            .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
            .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final boolean canReadRaidOnly = isAdminRole(requesterRole)
                || isHostOrParticipant(raid, requesterId);

        final RecordTrashPhotoPage page = this.recordPhotoQueryPort.query(raidId, trashType, cursor, size);
        final List<RecordTrashPhotoCursorResponse.TrashPhotoItem> items = page.photos().stream()
                .filter(view -> canReadRaidOnly || !RAID_ONLY_VISIBILITY.equals(view.visibility()))
                .map(view -> new RecordTrashPhotoCursorResponse.TrashPhotoItem(
                        view.photoId(),
                        view.objectKey(),
                        view.contentType(),
                        view.visibility(),
                        view.uploadedAt()))
                .toList();
        return new RecordTrashPhotoCursorResponse(raidId, trashType, items, page.nextCursor(), page.hasNext());
    }

    private boolean isHostOrParticipant(final Raid raid, @Nullable final UUID requesterId) {
        if (requesterId == null) {
            return false;
        }
        return requesterId.equals(raid.getCreatorId())
                || this.participationRepository.existsByRaidIdAndUserId(raid.getId(), requesterId);
    }

    private static boolean isAdminRole(@Nullable final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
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
     * 종류별 detection 수량 응답을 조립한다.
     *
     * <p>데이터 출처는 IoT {@code trash_detection} (9 종 {@link TrashClass}) 이다. {@code raid_id} 매칭 row 만 집계되며,
     * {@code detection_status='LOST'} 와 raid 미연결 detection 은 자동 제외된다. percent 분모는 응답에 포함된 detection 합계로
     * 계산하여 전체 합이 100% 가 되도록 정규화한다 (1.0 단위 반올림).</p>
     *
     * <p>vision model 신규 class id (9 종 enum 미정의) row 는 응답에서 스킵되며 warn 로그만 남긴다 — forward-compat.</p>
     *
     * <p>photoCount 는 {@link RecordPhotoQueryPort#count} 로, photosEndpoint 는 절대 path 로 채운다.</p>
     *
     * @param raidId 조회할 레이드 ID
     * @return 종류별 detection 수량 응답 목록 (count 내림차순)
     */
    private List<CollectionByType> buildCollectionByType(final UUID raidId) {
        final List<Object[]> aggregates = this.trashDetectionRepository.aggregateByRaidClassId(raidId);
        if (aggregates.isEmpty()) {
            return List.of();
        }
        // 1단계: 응답에 포함될 row 만 resolve. 미지원 class_id 는 분모에서도 제외하여 percent 합계 100% invariant 를 보장한다.
        final List<ResolvedRow> resolved = new ArrayList<>(aggregates.size());
        for (final Object[] row : aggregates) {
            final int classId = ((Number) row[0]).intValue();
            final long count = ((Number) row[2]).longValue();
            try {
                final TrashReportType reportType =
                    TrashClassMapper.fromTrashClass(TrashClass.fromClassId(classId));
                resolved.add(new ResolvedRow(reportType, count));
            } catch (final IllegalArgumentException ex) {
                log.warn("record detail: 미지원 trash_detection class_id 스킵 — classId={}, count={}", classId, count);
            }
        }
        if (resolved.isEmpty()) {
            return List.of();
        }
        // 2단계: 응답에 포함되는 row 의 count 합으로 분모 결정 후 percent 계산
        long sum = 0L;
        for (final ResolvedRow row : resolved) {
            sum += row.count();
        }
        final long total = sum;
        return resolved.stream()
            .map(r -> new CollectionByType(
                r.reportType(),
                r.reportType().label(),
                r.count(),
                calculatePercent(r.count(), total),
                this.recordPhotoQueryPort.count(raidId, r.reportType()),
                buildPhotosEndpoint(raidId, r.reportType())
            ))
            .toList();
    }

    private static String buildPhotosEndpoint(final UUID raidId, final TrashReportType reportType) {
        return PHOTOS_ENDPOINT_PREFIX + raidId + PHOTOS_ENDPOINT_SUFFIX + reportType.name();
    }

    private record ResolvedRow(TrashReportType reportType, long count) {}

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
