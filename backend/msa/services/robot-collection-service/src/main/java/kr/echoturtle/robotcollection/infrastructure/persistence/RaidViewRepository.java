package kr.echoturtle.robotcollection.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * raid_view projection JPA Repository.
 *
 * <p>{@code cumulative/official-count} endpoint 의 native JOIN 쿼리 및 후속 heatmap endpoint 가
 * 이 테이블을 공유한다. 멱등 upsert 는 {@link RaidViewProjectionService} 가 담당한다.</p>
 *
 * @since 2026-05-16
 */
public interface RaidViewRepository extends JpaRepository<RaidViewEntity, UUID> {
}
