package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Web Push 발송 결과별 구독 상태 갱신 책임 컴포넌트.
 *
 * <p>모든 메서드는 {@link Propagation#REQUIRES_NEW} 로 별도 트랜잭션을 연다.
 * fanout orchestrator 가 트랜잭션 없이 외부 HTTP 호출을 수행하더라도
 * 각 상태 갱신 연산이 독립적으로 commit 된다.</p>
 *
 * @since 2026-05-07
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushFailureTracker {

    private final PushSubscriptionJpaRepository repository;
    private final WebPushProperties properties;
    private final Clock systemClock;

    /**
     * 201 / 202 성공 시 failure_count 를 0 으로 초기화한다.
     *
     * <p>일시 장애 후 회복된 구독이 다음 일시 실패에서 false-disable 되는 것을 방지한다.</p>
     *
     * @param subscriptionId 성공한 구독 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(final UUID subscriptionId) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.repository.resetFailure(subscriptionId, now);
    }

    /**
     * 404 / 410 응답 수신 시 구독을 즉시 소프트 삭제한다.
     *
     * <p>endpoint 가 push service 에서 영구 폐기된 것으로 처리한다.</p>
     *
     * @param subscriptionId 영구 삭제 처리할 구독 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPermanentGone(final UUID subscriptionId) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.repository.markDisabledById(subscriptionId, now);
    }

    /**
     * 429 / 5xx 일시 장애 시 failure_count 를 증가시키고 임계치 도달 시 자동 비활성화한다.
     *
     * <p>설정된 {@code notification.web-push.sender.failure-threshold} 를 기준으로 판단한다.</p>
     *
     * @param subscriptionId 실패한 구독 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordTransientFailure(final UUID subscriptionId) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final int threshold = resolveThreshold();
        this.repository.incrementFailureAndDisableIfThreshold(subscriptionId, now, threshold);
    }

    private int resolveThreshold() {
        if (this.properties.sender() != null) {
            return this.properties.sender().failureThreshold();
        }
        return 5;
    }
}
