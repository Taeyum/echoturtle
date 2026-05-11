package kr.echoturtle.user.infrastructure.kafka;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * User 도메인 이벤트를 Outbox 패턴으로 발행하는 Infrastructure 컴포넌트.
 *
 * <p>직접 Kafka에 발행하지 않고 {@link OutboxPublisher}를 통해 Outbox 레코드를 삽입한다.
 * {@link kr.echoturtle.common.event.PollingOutboxRelay}가 비동기로 Kafka에 전달한다.</p>
 *
 * <p>호출자가 활성 트랜잭션 안에서 이 메서드를 호출해야 한다 (MANDATORY 전파 전략).
 * 트랜잭션 없이 호출하면 {@code IllegalTransactionStateException}이 발생한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserEventPublisher {

    private final OutboxPublisher outboxPublisher;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;

    /**
     * 사용자 생성 이벤트를 Outbox에 저장한다.
     *
     * <p>호출자가 활성 도메인 트랜잭션 안에서 호출해야 한다.</p>
     *
     * @param userId       생성된 사용자 ID
     * @param accountState 계정 상태
     * @param role         권한
     * @param nickname     닉네임 (nullable)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publishUserCreated(UUID userId, String accountState, String role, String nickname) {
        UserCreatedPayload payload = new UserCreatedPayload(userId, accountState, role, nickname);
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
            this.uuidV7Generator.next().toString(),
            "/turtle/user-service",
            "user.created.v1",
            OffsetDateTime.now(this.clock),
            payload
        );
        this.outboxPublisher.publish(
            "User",
            userId.toString(),
            envelope,
            userId.toString(),
            null,
            null
        );
        log.debug("user.created.v1 Outbox 저장: userId={}", userId);
    }

    /**
     * 사용자 갱신 이벤트를 Outbox에 저장한다.
     *
     * <p>호출자가 활성 도메인 트랜잭션 안에서 호출해야 한다.</p>
     *
     * @param userId       사용자 ID
     * @param accountState 계정 상태
     * @param role         권한
     * @param nickname     닉네임 (nullable)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publishUserUpdated(UUID userId, String accountState, String role, String nickname) {
        UserUpdatedPayload payload = new UserUpdatedPayload(userId, accountState, role, nickname);
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
            this.uuidV7Generator.next().toString(),
            "/turtle/user-service",
            "user.updated.v1",
            OffsetDateTime.now(this.clock),
            payload
        );
        this.outboxPublisher.publish(
            "User",
            userId.toString(),
            envelope,
            userId.toString(),
            null,
            null
        );
        log.debug("user.updated.v1 Outbox 저장: userId={}", userId);
    }

    /**
     * user.created.v1 이벤트 페이로드.
     *
     * @param userId       사용자 ID
     * @param accountState 계정 상태
     * @param role         권한
     * @param nickname     닉네임
     */
    public record UserCreatedPayload(UUID userId, String accountState, String role, String nickname) {}

    /**
     * user.updated.v1 이벤트 페이로드.
     *
     * @param userId       사용자 ID
     * @param accountState 계정 상태
     * @param role         권한
     * @param nickname     닉네임
     */
    public record UserUpdatedPayload(UUID userId, String accountState, String role, String nickname) {}
}
