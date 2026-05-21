package kr.echoturtle.monolithicapp.iot.application.port.out;

import java.util.List;
import java.util.UUID;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;

/**
 * 쓰레기 검출 도메인 저장 Port — 도메인 계층이 인프라에 의존하지 않도록 인터페이스로 격리한다.
 *
 * @since 2026-05
 */
public interface TrashDetectionRepository {

    /**
     * 쓰레기 검출 도메인 엔티티를 저장한다.
     *
     * <p>{@code trash_id} UNIQUE constraint 위반 시 {@code DataIntegrityViolationException} 이
     * 발생하며 호출부에서 dedup 처리를 담당한다.</p>
     *
     * @param trashDetection 저장할 도메인 엔티티
     * @since 2026-05
     */
    void save(TrashDetection trashDetection);

    /**
     * 특정 raid 의 9 종 class 별 detection 카운트를 집계하여 내림차순으로 반환한다.
     *
     * <p>{@code detection_status='LOST'} row 는 제외한다 (추적 실패는 user-facing 응답에서 노이즈).
     * raid 미연결 detection ({@code raid_id IS NULL}) 도 자동 제외된다.
     *
     * @param raidId 레이드 ID
     * @return {@code Object[]{class_id(Number), class_name(String), count(Number)}} count 내림차순. detection 이 없으면 빈 리스트. never {@code null}
     * @since 2026-05-08
     */
    List<Object[]> aggregateByRaidClassId(UUID raidId);

    /**
     * 모든 공식 플로깅에 연결된 유효 감지 건수를 합산한다.
     *
     * <p>{@code detection_status='LOST'} row 와 공식 플로깅이 아닌 raid 는 제외한다.</p>
     *
     * @return 공식 플로깅 누적 수거 건수
     * @since 2026-05
     */
    long countOfficialCollectedDetections();

    /**
     * 특정 raid/class의 IoT 감지 이미지가 있는 detection 목록을 최신순으로 조회한다.
     *
     * @param raidId raid ID
     * @param classId IoT vision class id
     * @param limit 최대 조회 개수
     * @return IoT 감지 이미지 목록
     * @since 2026-05
     */
    List<TrashDetectionPhotoView> findDetectionPhotosByRaidAndClassId(UUID raidId, int classId, int limit);

    record TrashDetectionPhotoView(
            UUID detectionId,
            int classId,
            String className,
            String imageUrl,
            java.time.OffsetDateTime observedAt
    ) {
    }
}
