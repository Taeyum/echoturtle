package kr.echoturtle.monolithicapp.notification.infrastructure.scheduler;

import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import kr.echoturtle.monolithicapp.notification.infrastructure.webpush.WebPushMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 만료된 또는 장기 실패한 푸시 구독을 주기적으로 소프트 삭제하는 cleanup 스케줄러.
 *
 * <p>기본값 매일 03:30 KST ({@code "0 30 3 * * *"}) 에 실행된다.
 * {@link SchedulerLock} 으로 다중 인스턴스 환경에서 중복 실행을 방지한다.</p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushSubscriptionCleanupScheduler {

    private final PushSubscriptionJpaRepository repository;
    private final WebPushMetrics metrics;
    private final Clock systemClock;

    /**
     * 만료된 활성 구독을 일괄 소프트 삭제한다.
     *
     * <p>단일 set-based UPDATE 로 처리하여 트랜잭션 크기를 최소화한다.
     * 비활성 처리된 row 수를 metric 과 로그에 기록한다.</p>
     */
    @Scheduled(cron = "${notification.web-push.sender.cleanup.cron}")
    @SchedulerLock(
            name = "pushSubscriptionCleanup",
            lockAtMostFor = "${notification.web-push.sender.cleanup.lock-at-most}",
            lockAtLeastFor = "30s"
    )
    @Transactional
    public void disableExpired() {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final int affected = this.repository.markDisabledForExpired(now);
        log.info("push subscription cleanup: disabled {} expired rows", affected);
        if (affected > 0) {
            this.metrics.recordCleanup(affected);
        }
    }
}
