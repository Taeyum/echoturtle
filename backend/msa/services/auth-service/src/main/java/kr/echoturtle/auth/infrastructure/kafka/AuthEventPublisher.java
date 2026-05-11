package kr.echoturtle.auth.infrastructure.kafka;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * auth-service 도메인 이벤트를 Outbox 패턴으로 발행한다.
 *
 * <p>Kafka 직접 발행을 수행하지 않는다.
 * {@link OutboxPublisher} 가 도메인 트랜잭션과 동일한 DB 트랜잭션에 {@code outbox_events} 를 삽입하고,
 * {@link kr.echoturtle.common.event.PollingOutboxRelay} 가 주기적으로 폴링하여 Kafka 에 발행한다.</p>
 *
 * <p>ArchUnit Rule 5 (NO_SELF_CONSUME): auth-service 가 자신의 토픽을 구독하는 패턴은 금지한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthEventPublisher {

    private static final String SOURCE = "/turtle/auth-service";

    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 사용자 로그인 이벤트를 Outbox 에 삽입한다.
     *
     * <p>호출자가 도메인 트랜잭션 안에서 이 메서드를 호출해야 한다.
     * {@link OutboxPublisher} 의 {@code MANDATORY} 전파 전략에 의해 트랜잭션이 없으면 즉시 실패한다.</p>
     *
     * @param userId     로그인 사용자 ID
     * @param provider   OAuth provider 식별자
     * @param externalId provider 측 사용자 ID
     */
    @Transactional
    public void publishLoginEvent(final UUID userId, final String provider, final String externalId) {
        final String eventId = UUID.randomUUID().toString();
        final LoginEventPayload payload = new LoginEventPayload(
                userId.toString(), provider, externalId, OffsetDateTime.now(this.clock).toString()
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                SOURCE,
                "auth.login.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        this.outboxPublisher.publish(
                "AuthLogin",
                userId.toString(),
                envelope,
                userId.toString(),
                null,
                null
        );
        log.debug("[Auth] login 이벤트 Outbox 삽입 완료: userId={}", userId);
    }

    /**
     * 사용자 로그아웃 이벤트를 Outbox 에 삽입한다.
     *
     * @param userId   로그아웃 사용자 ID
     * @param familyId Refresh Token family ID
     */
    @Transactional
    public void publishLogoutEvent(final UUID userId, final UUID familyId) {
        final String eventId = UUID.randomUUID().toString();
        final LogoutEventPayload payload = new LogoutEventPayload(
                userId.toString(), familyId.toString(), OffsetDateTime.now(this.clock).toString()
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                SOURCE,
                "auth.logout.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        this.outboxPublisher.publish(
                "AuthLogout",
                userId.toString(),
                envelope,
                userId.toString(),
                null,
                null
        );
        log.debug("[Auth] logout 이벤트 Outbox 삽입 완료: userId={}, familyId={}", userId, familyId);
    }

    /**
     * 로그인 이벤트 페이로드.
     *
     * @param userId     사용자 ID
     * @param provider   OAuth provider 식별자
     * @param externalId provider 측 사용자 ID
     * @param loginAt    로그인 시각
     */
    public record LoginEventPayload(
            String userId,
            String provider,
            String externalId,
            String loginAt
    ) {}

    /**
     * 로그아웃 이벤트 페이로드.
     *
     * @param userId   사용자 ID
     * @param familyId Refresh Token family ID
     * @param logoutAt 로그아웃 시각
     */
    public record LogoutEventPayload(
            String userId,
            String familyId,
            String logoutAt
    ) {}
}
