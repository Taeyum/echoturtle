package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.ActivityLog;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * 사용자 활동 로그 JPA Repository.
 *
 * <p>UUIDv7 {@code id} 기준 cursor pagination 을 지원한다. 첫 페이지 요청은
 * {@link #findByUserIdOrderByIdDesc} 로, 후속 페이지는
 * {@link #findByUserIdAndIdLessThanOrderByIdDesc} 로 처리한다. {@code id DESC} 만으로
 * 시간 순 정렬이 보장되어 occurred_at cursor 대비 동시성/중복 문제가 적다.</p>
 *
 * @since 2026-05-19
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {

    /**
     * cursor 첫 요청 — 사용자의 최근 활동을 limit 건 반환한다.
     *
     * @param userId 사용자 ID
     * @param limit  최대 반환 건수 (보통 페이지 크기 + 1)
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-05-19
     */
    List<ActivityLog> findByUserIdOrderByIdDesc(UUID userId, Limit limit);

    /**
     * cursor 후속 요청 — cursor 보다 이전 활동을 limit 건 반환한다.
     *
     * @param userId 사용자 ID
     * @param cursor 이전 페이지의 마지막 로그 ID (UUIDv7)
     * @param limit  최대 반환 건수 (보통 페이지 크기 + 1)
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-05-19
     */
    List<ActivityLog> findByUserIdAndIdLessThanOrderByIdDesc(UUID userId, UUID cursor, Limit limit);
}
