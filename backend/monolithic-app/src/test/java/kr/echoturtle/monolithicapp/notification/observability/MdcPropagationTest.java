package kr.echoturtle.monolithicapp.notification.observability;

import io.micrometer.observation.ObservationRegistry;
import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.notification.domain.Notification;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@Import(MdcPropagationTest.ListenerConfig.class)
class MdcPropagationTest extends AbstractIntegrationTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private CapturingListener capturingListener;

    @Autowired(required = false)
    private ObservationRegistry observationRegistry;

    @Nested
    @DisplayName("AFTER_COMMIT + @Async MDC 전파")
    class AfterCommitAsyncMdcPropagation {

        @Test
        @Transactional
        @DisplayName("트랜잭션 커밋 후 비동기 리스너에서 traceId MDC 값이 보존된다")
        void afterCommit_asyncListener_preservesMdcTraceId() throws Exception {
            // given
            final String expectedTraceId = "test-" + UUID.randomUUID();
            MDC.put("traceId", expectedTraceId);
            capturingListener.reset();

            try {
                final Notification notification = Notification.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        NotificationType.RAID_START,
                        "테스트 알림",
                        "MDC 전파 검증용",
                        null,
                        Map.of("raidId", UUID.randomUUID().toString()),
                        Clock.systemUTC()
                );

                // when: AFTER_COMMIT 이벤트 발행 후 트랜잭션 커밋
                eventPublisher.publishEvent(new NotificationCreatedEvent(
                        notification.getId(),
                        notification.getUserId(),
                        notification.getType().name(),
                        notification.getTitle(),
                        notification.getBody(),
                        notification.getLinkUrl(),
                        notification.getReadAt(),
                        notification.getCreatedAt(),
                        notification.getDedupKey(),
                        MDC.get("traceId")
                ));
                TestTransaction.flagForCommit();
                TestTransaction.end();

                // then: 비동기 리스너가 traceId 를 보존했는지 최대 5초 대기
                final String capturedTraceId = capturingListener.awaitTraceId(5, TimeUnit.SECONDS);

                assertThat(capturedTraceId)
                        .as("AFTER_COMMIT + @Async 분기에서 MDC traceId 가 보존되어야 한다")
                        .isEqualTo(expectedTraceId);
            } finally {
                MDC.remove("traceId");
            }
        }
    }

    @Nested
    @DisplayName("ObservationRegistry 활성화 검증")
    class ObservationContextPropagation {

        @Test
        @DisplayName("ObservationRegistry 가 활성화된 경우 noop registry 가 아닌 실제 registry 가 주입된다")
        void observationRegistry_whenActive_isNotNoop() {
            // given: ObservationRegistry 는 선택 주입 (@Autowired required=false)
            if (observationRegistry == null) {
                return;
            }

            // then: noop registry 가 아닌 실제 구현체여야 한다
            assertThat(observationRegistry)
                    .as("ObservationRegistry 가 활성화되어 있어야 한다")
                    .isNotSameAs(ObservationRegistry.NOOP);
        }
    }

    /**
     * MDC 전파 검증을 위한 테스트 전용 리스너 Bean 설정.
     */
    @TestConfiguration
    static class ListenerConfig {

        @Component
        static class CapturingListenerImpl implements CapturingListener {

            private final AtomicReference<CompletableFuture<String>> futureRef =
                    new AtomicReference<>(new CompletableFuture<>());

            @Override
            @Async("notificationCreationExecutor")
            @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
            public void onNotificationCreated(final NotificationCreatedEvent event) {
                // 비동기 워커 스레드에서 MDC 값을 캡처한다
                this.futureRef.get().complete(MDC.get("traceId"));
            }

            @Override
            public String awaitTraceId(final long timeout, final TimeUnit unit) throws Exception {
                return this.futureRef.get().get(timeout, unit);
            }

            @Override
            public void reset() {
                this.futureRef.set(new CompletableFuture<>());
            }
        }
    }

    /**
     * 비동기 이벤트 리스너 캡처 계약.
     */
    interface CapturingListener {

        void onNotificationCreated(NotificationCreatedEvent event);

        String awaitTraceId(long timeout, TimeUnit unit) throws Exception;

        void reset();
    }
}
