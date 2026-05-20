package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.Badge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 뱃지 마스터 JPA Repository.
 *
 * @since 2026-05-11
 */
public interface BadgeRepository extends JpaRepository<Badge, UUID> {

    /**
     * 뱃지 코드로 단건 조회한다.
     *
     * @param code 뱃지 코드 (UNIQUE)
     * @return 뱃지 Optional
     * @since 2026-05-11
     */
    Optional<Badge> findByCode(String code);

    /**
     * 뱃지 코드 컬렉션으로 뱃지를 일괄 조회한다.
     *
     * <p>단일 IN 쿼리로 처리하여 N+1 을 방지한다.</p>
     *
     * @param codes 뱃지 코드 컬렉션
     * @return 코드에 해당하는 뱃지 목록
     * @since 2026-05-11
     */
    List<Badge> findByCodeIn(Collection<String> codes);

    /**
     * 전체 뱃지 목록을 point_threshold 오름차순으로 반환한다.
     *
     * @return 뱃지 목록
     * @since 2026-05-11
     */
    List<Badge> findAllByOrderByPointThresholdAsc();
}
