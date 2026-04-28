package kr.echoturtle.monolithicapp.notification.integration._support;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 알림 통합 테스트 전용 JDBC 조회 헬퍼.
 *
 * <p>Spring Data JPA의 1차 캐시 영향을 받지 않도록 native JDBC로 직접 조회한다.</p>
 *
 * @since 2026-04-28
 */
@Component
@RequiredArgsConstructor
public class NotificationTestQueries {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 지정 사용자와 dedup_key로 알림이 존재하는지 확인한다.
     *
     * @param userId   사용자 ID
     * @param dedupKey 중복 방지 키
     * @return 알림 존재 여부
     * @since 2026-04-28
     */
    public boolean existsByUserIdAndDedupKey(final UUID userId, final String dedupKey) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND dedup_key = ?",
                Integer.class,
                userId,
                dedupKey
        );
        return count != null && count > 0;
    }

    /**
     * 지정 사용자의 알림 총 건수를 반환한다.
     *
     * @param userId 사용자 ID
     * @return 알림 건수
     * @since 2026-04-28
     */
    public int countByUserId(final UUID userId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ?",
                Integer.class,
                userId
        );
        return count == null ? 0 : count;
    }
}
