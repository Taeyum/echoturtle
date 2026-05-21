package kr.echoturtle.common.event;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Outbox 메시지 저장소 인터페이스.
 *
 * <p>미발행 Outbox 레코드를 생성 시각 오름차순으로 조회하여 {@link OutboxReader}에 제공한다.
 * 발행 완료 기록은 conditional update ({@link #markPublishedIfUnpublished})로 처리하여
 * idempotent + optimistic lock 충돌 회피를 보장한다.</p>
 *
 * @since 2026-05-10
 */
public interface OutboxRepository extends JpaRepository<OutboxEntity, Long> {

    /**
     * 미발행 Outbox 레코드를 생성 시각 오름차순으로 조회한다.
     *
     * <p>폴링 릴레이의 chunk 처리에 사용하며, {@link Pageable}로 최대 조회 건수를 제한한다.
     * 한 번의 폴링 사이클에 1,000건을 초과하지 않도록 호출자가 Pageable을 구성해야 한다.</p>
     *
     * @param pageable 조회 범위 및 최대 건수 제한
     * @return 미발행 {@link OutboxEntity} 목록 (없으면 빈 리스트)
     */
    @Query("SELECT o FROM OutboxEntity o WHERE o.publishedAt IS NULL ORDER BY o.createdAt ASC")
    List<OutboxEntity> findUnpublished(Pageable pageable);

    /**
     * 미발행 상태인 경우에만 발행 완료 시각을 갱신한다 (conditional update).
     *
     * <p>select-then-update 패턴 대비 DB round-trip 1 회 감소 + optimistic lock 충돌 회피.
     * 이미 published 인 row 또는 존재하지 않는 id 는 update count 0 으로 idempotent 처리된다.</p>
     *
     * @param id          갱신할 {@link OutboxEntity} id
     * @param publishedAt 기록할 발행 완료 시각
     * @return 실제 갱신된 row 수 (0 또는 1)
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           UPDATE OutboxEntity o
              SET o.publishedAt = :publishedAt,
                  o.version = o.version + 1
            WHERE o.id = :id
              AND o.publishedAt IS NULL
           """)
    int markPublishedIfUnpublished(@Param("id") Long id,
                                    @Param("publishedAt") OffsetDateTime publishedAt);
}
