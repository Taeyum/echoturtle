package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * 활동 로그 JPA Repository.
 *
 * <p>UUIDv7 cursor 페이지네이션을 지원한다.
 * 첫 요청은 {@link #findByUserIdOrderByIdDesc}, 후속 요청은 {@link #findByUserIdAndIdLessThanOrderByIdDesc}로 처리한다.</p>
 *
 * <p>Spring Data 3.2+ {@code Limit} 파라미터를 사용한다.</p>
 *
 * @since 2026-04-23
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {

    /**
     * cursor 첫 요청 — 사용자의 최근 활동 로그를 limit 건 반환한다.
     *
     * @param userId 사용자 ID
     * @param limit  최대 반환 건수
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-04-23
     */
    List<ActivityLog> findByUserIdOrderByIdDesc(UUID userId, Limit limit);

    /**
     * cursor 후속 요청 — cursor(UUID)보다 이전 활동 로그를 limit 건 반환한다.
     *
     * <p>UUIDv7은 시간 순 정렬 보장으로 cursor 기반 페이지네이션이 가능하다.</p>
     *
     * @param userId 사용자 ID
     * @param cursor 이전 페이지의 마지막 로그 ID (UUIDv7)
     * @param limit  최대 반환 건수
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-04-23
     */
    List<ActivityLog> findByUserIdAndIdLessThanOrderByIdDesc(UUID userId, UUID cursor, Limit limit);

    List<ActivityLog> findByUserIdAndRefIdInAndActivityTypeIn(
            UUID userId,
            List<UUID> refIds,
            List<ActivityType> activityTypes
    );

    long countByUserIdAndActivityType(UUID userId, ActivityType activityType);

    List<ActivityLog> findByUserIdAndActivityTypeOrderByOccurredAtDesc(UUID userId, ActivityType activityType);
}
