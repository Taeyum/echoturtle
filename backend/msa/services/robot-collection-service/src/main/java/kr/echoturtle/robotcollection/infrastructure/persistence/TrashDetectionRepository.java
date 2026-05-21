package kr.echoturtle.robotcollection.infrastructure.persistence;

import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * {@code robot_collection.trash_detection} 테이블에 대한 JPA Repository.
 *
 * <p>파생 메서드는 후속 detection consumer 와 cumulative endpoint 가 필요로 하는
 * 최소 쿼리만 선언한다.</p>
 *
 * @since 2026-05-17
 */
public interface TrashDetectionRepository extends JpaRepository<TrashDetectionEntity, UUID> {

    /**
     * 레이드에 속한 검출 건 중 지정 상태를 제외한 수를 반환한다.
     *
     * <p>후속 cumulative endpoint 에서 LOST 상태를 제외하고 활성 검출 건수를 집계할 때 사용한다.</p>
     *
     * @param raidId          레이드 ID
     * @param detectionStatus 제외할 검출 상태
     * @return 해당 조건을 만족하는 행 수
     * @since 2026-05-17
     */
    long countByRaidIdAndDetectionStatusNot(UUID raidId, DetectionStatus detectionStatus);

    /**
     * 기기 식별자와 기기 로컬 쓰레기 식별자로 검출 row 를 조회한다.
     *
     * <p>at-least-once 환경에서 멱등 삽입 전 중복 여부를 확인할 때 사용한다.</p>
     *
     * @param deviceId 기기 식별자
     * @param trashId  기기 로컬 쓰레기 식별자
     * @return 검출 entity, 없으면 empty
     * @since 2026-05-17
     */
    Optional<TrashDetectionEntity> findByDeviceIdAndTrashId(String deviceId, String trashId);
}
