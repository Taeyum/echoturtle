package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import java.util.List;
import java.util.UUID;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository.TrashDetectionPhotoView;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 쓰레기 검출 도메인 저장 Port 구현체 — JPA 를 통해 PostgreSQL 에 저장한다.
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class TrashDetectionRepositoryAdapter implements TrashDetectionRepository {

    private final TrashDetectionJpaRepository jpaRepository;

    /**
     * 쓰레기 검출 도메인 엔티티를 JPA Entity 로 변환하여 저장한다.
     *
     * @param trashDetection 저장할 도메인 엔티티
     * @since 2026-05
     */
    @Override
    public void save(final TrashDetection trashDetection) {
        this.jpaRepository.save(TrashDetectionJpaEntity.from(trashDetection));
    }

    /**
     * raid 단위 9 종 class 별 detection 카운트 집계 — JPA Spring Data 쿼리에 위임한다.
     *
     * @param raidId 레이드 ID
     * @return {@code Object[]{class_id, class_name, count}} 내림차순
     * @since 2026-05-08
     */
    @Override
    public List<Object[]> aggregateByRaidClassId(final UUID raidId) {
        return this.jpaRepository.aggregateByRaidClassId(raidId);
    }

    @Override
    public long countOfficialCollectedDetections() {
        return this.jpaRepository.countOfficialCollectedDetections();
    }

    @Override
    public List<TrashDetectionPhotoView> findDetectionPhotosByRaidAndClassId(
            final UUID raidId,
            final int classId,
            final int limit
    ) {
        return this.jpaRepository
                .findTop50ByRaidIdAndClassIdAndImageUrlIsNotNullAndDetectionStatusNotOrderByObservedAtDesc(
                        raidId, classId, "LOST")
                .stream()
                .limit(Math.max(1, Math.min(limit, 50)))
                .map(entity -> new TrashDetectionPhotoView(
                        entity.getId(),
                        entity.getClassId(),
                        entity.getClassName(),
                        entity.getImageUrl(),
                        entity.getObservedAt()))
                .toList();
    }
}
