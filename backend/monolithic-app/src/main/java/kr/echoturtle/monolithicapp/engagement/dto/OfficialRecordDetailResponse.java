package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import org.jspecify.annotations.Nullable;

/**
 * 완료된 official 레이드의 상세 화면용 read response 를 정의한다.
 *
 * <p>참여자·수거 통계, 종류별 수거 수량, 공식 heatmap, 종류별 사진 endpoint hint 를 단일 contract 로 묶는다.
 * Phase 1 에서는 종류별 사진 metadata 가 아직 없어 collectionByType 의 photoCount=0, photosEndpoint=null 로 반환한다.
 * <p>raid 생성 시 location 정보가 누락된 경우 (engagement_raid 의 location_name·location_lat·location_lng 컬럼은 모두 nullable) location 객체 자체를 null 로 반환한다. frontend 는 location === null 분기에서 위치 표시·heatmap 표시를 모두 스킵한다.
 *
 * @since 2026-05-08
 */
public record OfficialRecordDetailResponse(
    UUID raidId,
    RaidType type,
    RaidStatus status,
    String title,
    @Nullable String description,
    @Nullable Location location,
    Instant scheduledAt,
    @Nullable Instant startAt,
    @Nullable Instant endAt,
    Summary summary,
    Heatmap heatmap,
    List<CollectionByType> collectionByType
) {

    /** uncollected metric 의 가용성을 나타낸다. */
    public enum UncollectedStatus {
        NOT_AVAILABLE,
        AVAILABLE
    }

    /** 참여자·수거 통계와 미수거 metric 을 묶는다. */
    public record Summary(
        long participantCount,
        long collectedCount,
        UncollectedMetric uncollected
    ) {
    }

    /** 미수거 metric 의 가용성과 추정 count 를 함께 표현한다. */
    public record UncollectedMetric(
        UncollectedStatus status,
        @Nullable Long count
    ) {
    }

    /** raid 위치 표시 정보를 나타낸다. */
    public record Location(
        String name,
        double lat,
        double lng
    ) {
    }

    /** raid heatmap tile 의 모음을 나타낸다. */
    public record Heatmap(
        List<HeatmapTile> tiles
    ) {
    }

    /** heatmap tile 의 위치와 raw count 를 나타낸다. density 분류는 frontend 가 처리한다. */
    public record HeatmapTile(
        String tileId,
        double latitude,
        double longitude,
        long count
    ) {
    }

    /** 종류별 수거 수량과 종류별 사진 endpoint hint 를 나타낸다. */
    public record CollectionByType(
        TrashReportType type,
        String label,
        long count,
        double percent,
        long photoCount,
        @Nullable String photosEndpoint
    ) {
    }
}
