package kr.echoturtle.engagement.application.port;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * robot-collection-service 실시간 쓰레기 통계 조회 Port.
 *
 * <p>engagement 도메인이 robot-collection-service 의 구현 세부 사항에 의존하지 않도록 격리한다.
 * adapter 는 robot-collection-service {@code GET /internal/raids/{raidId}/trash-stats} 와
 * {@code GET /internal/raids/{raidId}/trash-photos} 를 통해 데이터를 조회한다.</p>
 *
 * @since 2026-05-18
 */
public interface RobotCollectionLiveTrashPort {

    /**
     * 레이드 실시간 클래스별 쓰레기 검출 건수 통계를 조회한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면
     * {@link RaidNotFoundUpstream} 을 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return Sealed 결과 — {@link LiveStatsResult.Ok} 또는 {@link RaidNotFoundUpstream}
     * @since 2026-05-18
     */
    LiveStatsResult fetchLiveStats(UUID raidId);

    /**
     * 레이드의 특정 클래스 실시간 쓰레기 검출 이미지 목록을 조회한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면
     * {@link RaidNotFoundUpstream} 을 반환한다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId IoT vision 클래스 번호
     * @param size    최대 반환 건수 (1~50)
     * @return Sealed 결과 — {@link LivePhotosResult.Ok} 또는 {@link RaidNotFoundUpstream}
     * @since 2026-05-18
     */
    LivePhotosResult fetchLivePhotos(UUID raidId, int classId, int size);

    // ─── 결과 타입 ──────────────────────────────────────────────────────────────

    /**
     * 클래스별 검출 건수 항목.
     *
     * @param classId   IoT vision 클래스 번호
     * @param className IoT vision 클래스 식별명
     * @param count     검출 건수 (LOST 제외)
     * @since 2026-05-18
     */
    record TrashTypeCountView(int classId, String className, long count) {}

    /**
     * 검출 이미지 단건 항목.
     *
     * @param detectionId 검출 ID
     * @param classId     IoT vision 클래스 번호
     * @param className   IoT vision 클래스 식별명
     * @param imageUrl    캡처 이미지 URL
     * @param observedAt  센서 관측 일시
     * @since 2026-05-18
     */
    record PhotoItemView(
            UUID detectionId,
            int classId,
            String className,
            String imageUrl,
            OffsetDateTime observedAt
    ) {}

    /**
     * 실시간 통계 조회 Sealed 결과.
     *
     * @since 2026-05-18
     */
    sealed interface LiveStatsResult permits LiveStatsResult.Ok, RaidNotFoundUpstream {

        /**
         * 조회 성공 결과.
         *
         * @param raidId           레이드 ID
         * @param totalCount       LOST 제외 총 검출 건수
         * @param collectionByType 클래스별 검출 건수 목록
         * @param updatedAt        서버 응답 시각
         * @since 2026-05-18
         */
        record Ok(
                UUID raidId,
                long totalCount,
                List<TrashTypeCountView> collectionByType,
                OffsetDateTime updatedAt
        ) implements LiveStatsResult {}
    }

    /**
     * 실시간 사진 조회 Sealed 결과.
     *
     * @since 2026-05-18
     */
    sealed interface LivePhotosResult permits LivePhotosResult.Ok, RaidNotFoundUpstream {

        /**
         * 조회 성공 결과.
         *
         * @param raidId  레이드 ID
         * @param classId IoT vision 클래스 번호
         * @param photos  검출 이미지 항목 목록
         * @since 2026-05-18
         */
        record Ok(UUID raidId, int classId, List<PhotoItemView> photos) implements LivePhotosResult {}
    }

    /**
     * robot-collection-service 가 레이드를 찾지 못한 결과 (OFFICIAL + ACTIVE 미충족 포함).
     *
     * @since 2026-05-18
     */
    record RaidNotFoundUpstream()
            implements LiveStatsResult, LivePhotosResult {}
}
