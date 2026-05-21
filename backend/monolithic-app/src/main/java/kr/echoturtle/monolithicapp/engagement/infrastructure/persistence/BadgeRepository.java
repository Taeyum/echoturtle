package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 뱃지 마스터 JPA Repository.
 *
 * @since 2026-04-23
 */
public interface BadgeRepository extends JpaRepository<Badge, UUID> {

    /**
     * 뱃지 코드로 단건 조회한다.
     *
     * @param code 뱃지 코드 (UNIQUE)
     * @return 뱃지 Optional
     * @since 2026-04-23
     */
    Optional<Badge> findByCode(String code);

    /**
     * 뱃지 코드 목록으로 뱃지를 일괄 조회한다 (N+1 방지용 IN 쿼리).
     *
     * @param codes 뱃지 코드 목록
     * @return 코드에 해당하는 뱃지 목록
     * @since 2026-05-08
     */
    List<Badge> findByCodeIn(List<String> codes);

    /**
     * 전체 뱃지 목록을 point_threshold 오름차순으로 반환한다 (뱃지 달성 판정 순회용).
     *
     * @return 뱃지 목록
     * @since 2026-04-23
     */
    List<Badge> findAllByOrderByPointThresholdAsc();
}
