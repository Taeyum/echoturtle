package kr.echoturtle.monolithicapp.notification.infrastructure.scheduler;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 만료 알림을 매일 03:00 KST에 일괄 정리한다.
 *
 * <p>읽음 처리된 알림은 90일, 읽지 않은 알림은 365일 이후 삭제한다.
 * 단일 트랜잭션에 1,000건 이상이 집중되지 않도록 chunk 500 row 단위로 반복 삭제한다.
 * 운영은 단일 인스턴스 전제이며 다중 인스턴스 진입 시 분산 락이 추가되어야 한다.</p>
 *
 * @since 2026-04-28
 */
@Slf4j
@Component
public class NotificationRetentionScheduler {

    private static final String DELETE_CHUNK_SQL = """
            DELETE FROM notifications
            WHERE id IN (
                SELECT id FROM notifications
                WHERE (read_at IS NOT NULL AND read_at < NOW() - INTERVAL '90 days')
                   OR (read_at IS NULL  AND created_at < NOW() - INTERVAL '365 days')
                ORDER BY id
                LIMIT 500
            )
            """;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Counter deletedCounter;

    /**
     * 의존성을 주입받아 스케줄러를 초기화한다.
     *
     * @param jdbcTemplate        JDBC 템플릿
     * @param transactionTemplate 트랜잭션 템플릿
     * @param meterRegistry       메트릭 레지스트리
     */
    public NotificationRetentionScheduler(
            final JdbcTemplate jdbcTemplate,
            final TransactionTemplate transactionTemplate,
            final MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.deletedCounter = Counter.builder("notifications.retention.deleted")
                .description("만료 알림 자동 정리로 삭제된 누적 row 수")
                .register(meterRegistry);
    }

    /**
     * 만료 알림 정리를 실행한다.
     *
     * <p>매일 03:00 KST에 자동으로 실행되며 테스트에서 직접 호출할 수 있다.
     * row count가 0이 될 때까지 chunk 500 단위로 반복 삭제한다.</p>
     */
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void runOnce() {
        log.info("만료 알림 정리 시작");
        long totalDeleted = 0L;
        int deleted;
        do {
            final Integer result = this.transactionTemplate.execute(
                    status -> this.jdbcTemplate.update(DELETE_CHUNK_SQL));
            deleted = result == null ? 0 : result;
            if (deleted > 0) {
                this.deletedCounter.increment(deleted);
                totalDeleted += deleted;
                log.debug("만료 알림 chunk 삭제: {}건", deleted);
            }
        } while (deleted > 0);
        log.info("만료 알림 정리 완료: 총 {}건 삭제", totalDeleted);
    }
}
