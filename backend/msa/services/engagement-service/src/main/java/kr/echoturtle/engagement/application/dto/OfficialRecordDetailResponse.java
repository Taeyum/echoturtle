package kr.echoturtle.engagement.application.dto;

import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TrashReportType;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 완료된 official 레이드의 상세 화면용 read response 를 정의한다.
 *
 * <p>참여자·수거 통계, 종류별 수거 수량, 공식 heatmap, 종류별 사진 endpoint hint 를 단일 contract 로 묶는다.
 * Phase 1 에서는 종류별 사진 metadata 가 아직 없어 collectionByType 의 photoCount=0, photosEndpoint=null 로 반환한다.</p>
 *
 * <p>raid 생성 시 location 정보가 누락된 경우 location 객체 자체를 null 로 반환한다.
 * frontend 는 location === null 분기에서 위치 표시·heatmap 표시를 모두 스킵한다.</p>
 *
 * @param raidId           레이드 ID
 * @param type             레이드 유형
 * @param status           레이드 상태 (항상 COMPLETED)
 * @param title            레이드 제목
 * @param description      레이드 설명 (nullable)
 * @param location         위치 정보 (nullable — locationName/lat/lng 중 하나라도 null 이면 null)
 * @param scheduledAt      예정 일시
 * @param startAt          시작 일시 (nullable)
 * @param endAt            종료 일시 (nullable)
 * @param summary          참여자·수거 통계
 * @param heatmap          수거 위치 heatmap 정보
 * @param collectionByType 종류별 수거 수량
 * @since 2026-05-11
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

    /**
     * uncollected metric 의 가용성을 나타낸다.
     *
     * @since 2026-05-11
     */
    public enum UncollectedStatus {

        /** 미수거 metric 을 계산할 수 없음. */
        NOT_AVAILABLE,

        /** 미수거 metric 이 사용 가능함. */
        AVAILABLE
    }

    /**
     * 참여자·수거 통계와 미수거 metric 을 묶는다.
     *
     * @param participantCount 활성 참여자 수 (APPLIED + VERIFIED + COMPLETED)
     * @param collectedCount   총 수거 건수
     * @param uncollected      미수거 metric
     * @since 2026-05-11
     */
    public record Summary(
            long participantCount,
            long collectedCount,
            UncollectedMetric uncollected
    ) {
    }

    /**
     * 미수거 metric 의 가용성과 추정 count 를 함께 표현한다.
     *
     * @param status 가용성 상태
     * @param count  미수거 추정 count (nullable — NOT_AVAILABLE 일 때 null)
     * @since 2026-05-11
     */
    public record UncollectedMetric(
            UncollectedStatus status,
            @Nullable Long count
    ) {
    }

    /**
     * raid 위치 표시 정보를 나타낸다.
     *
     * @param name 장소명
     * @param lat  위도
     * @param lng  경도
     * @since 2026-05-11
     */
    public record Location(
            String name,
            double lat,
            double lng
    ) {
    }

    /**
     * raid heatmap tile 의 모음을 나타낸다.
     *
     * @param tiles heatmap tile 목록
     * @since 2026-05-11
     */
    public record Heatmap(
            List<HeatmapTile> tiles
    ) {
    }

    /**
     * heatmap tile 의 위치와 raw count 를 나타낸다.
     *
     * <p>density 분류는 frontend 가 처리한다.</p>
     *
     * @param tileId    tile 식별자
     * @param latitude  위도
     * @param longitude 경도
     * @param count     원시 수거 건수
     * @since 2026-05-11
     */
    public record HeatmapTile(
            String tileId,
            double latitude,
            double longitude,
            long count
    ) {
    }

    /**
     * 종류별 수거 수량과 종류별 사진 endpoint hint 를 나타낸다.
     *
     * @param type          쓰레기 종류
     * @param label         종류 한국어 표시명
     * @param count         수거 건수
     * @param percent       전체 수거 대비 비율 (소수점 1자리, 1.0 단위 반올림)
     * @param photoCount    종류별 사진 수
     * @param photosEndpoint 종류별 사진 목록 endpoint (nullable — Phase 1: null)
     * @since 2026-05-11
     */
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
