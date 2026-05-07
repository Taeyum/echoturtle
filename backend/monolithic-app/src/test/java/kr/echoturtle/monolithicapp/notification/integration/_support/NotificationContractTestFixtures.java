package kr.echoturtle.monolithicapp.notification.integration._support;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 계약 테스트 전용 fixture 컴포넌트.
 *
 * <p>HTTP 계약 테스트에서 필요한 사용자 생성 및 알림 row 직접 삽입 헬퍼를 제공한다.
 * 도메인 fixture는 {@link NotificationIntegrationFixtures}를 재사용하고,
 * HTTP 측 전처리에 집중한다.</p>
 *
 * @since 2026-04-28
 */
@Component
public class NotificationContractTestFixtures {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    /**
     * REGISTERED 상태의 사용자를 생성하고 ID를 반환한다.
     *
     * @return 생성된 사용자 ID
     */
    public UUID createRegisteredUser() {
        return createRegisteredUserWithRole(UserRole.USER);
    }

    /**
     * REGISTERED 상태의 사용자를 지정 role로 생성하고 ID를 반환한다.
     *
     * @param role 생성할 사용자 role
     * @return 생성된 사용자 ID
     */
    public UUID createRegisteredUserWithRole(final UserRole role) {
        return this.transactionTemplate.execute(status -> {
            final UUID userId = this.uuidV7Generator.next();
            final User user = User.newRegistered(
                    userId,
                    "contract-" + userId + "@test.local",
                    "테스트유저-" + userId
            );
            if (role != UserRole.USER) {
                user.changeRole(role);
            }
            this.userRepository.save(user);
            return userId;
        });
    }

    /**
     * 지정 사용자에게 알림 row를 직접 삽입하고 알림 ID를 반환한다.
     *
     * <p>payload에 {@code "v":1} 키가 자동으로 포함된다.</p>
     *
     * @param userId   수신자 사용자 ID
     * @param dedupKey 중복 방지 키 (nullable)
     * @return 삽입된 알림 ID
     */
    public UUID insertNotification(final UUID userId, final String dedupKey) {
        final UUID notificationId = this.uuidV7Generator.next();
        this.jdbcTemplate.update(
                """
                INSERT INTO notifications(id, user_id, type, title, body, link_url, payload, dedup_key, read_at, created_at)
                VALUES (?, ?, 'RAID_END', '테스트 알림', '알림 본문입니다.', '/raids/test',
                        CAST('{"v":1,"raidId":"test"}' AS jsonb), ?, NULL, ?)
                """,
                notificationId,
                userId,
                dedupKey,
                OffsetDateTime.now()
        );
        return notificationId;
    }

    /**
     * 지정 사용자에게 N개의 알림 row를 직접 삽입한다.
     *
     * <p>각 알림은 고유 ID와 고유 dedup_key를 가진다.</p>
     *
     * @param userId 수신자 사용자 ID
     * @param count  삽입할 알림 수
     */
    public void insertNotifications(final UUID userId, final int count) {
        for (int i = 0; i < count; i++) {
            final UUID notificationId = this.uuidV7Generator.next();
            final String payload = "{\"v\":1,\"idx\":" + i + "}";
            this.jdbcTemplate.update(
                    """
                    INSERT INTO notifications(id, user_id, type, title, body, link_url, payload, dedup_key, read_at, created_at)
                    VALUES (?, ?, 'RAID_END', '테스트 알림', '알림 본문입니다.', '/raids/test',
                            CAST(? AS jsonb), ?, NULL, NOW())
                    """,
                    notificationId,
                    userId,
                    payload,
                    "RAID_END:test-" + i + "-" + userId
            );
        }
    }

    /**
     * 지정 사용자의 알림 수를 반환한다.
     *
     * @param userId 사용자 ID
     * @return 알림 총 건수
     */
    public int countNotifications(final UUID userId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ?",
                Integer.class,
                userId
        );
        return count == null ? 0 : count;
    }

    /**
     * 지정 사용자의 읽음 처리된 알림 수를 반환한다.
     *
     * @param userId 사용자 ID
     * @return 읽음 처리된 알림 건수
     */
    public int countReadNotifications(final UUID userId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND read_at IS NOT NULL",
                Integer.class,
                userId
        );
        return count == null ? 0 : count;
    }

    /**
     * 지정 사용자·dedup_key 조합의 알림 수를 반환한다.
     *
     * @param userId   사용자 ID
     * @param dedupKey 중복 방지 키
     * @return 해당 조합의 알림 row 수
     */
    public int countByUserIdAndDedupKey(final UUID userId, final String dedupKey) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND dedup_key = ?",
                Integer.class,
                userId,
                dedupKey
        );
        return count == null ? 0 : count;
    }
}
