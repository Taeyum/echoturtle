package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.port.CreateInAppCommand;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationCommandPort;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationId;
import kr.echoturtle.monolithicapp.notification.domain.Notification;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationInsertRepository;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * 알림 생성 포트 구현체.
 *
 * <p>{@code PROPAGATION_MANDATORY}를 사용하므로 반드시 기존 트랜잭션 안에서만 호출해야 한다.
 * 트랜잭션 밖에서 호출되면 {@link org.springframework.transaction.IllegalTransactionStateException}이 던져진다.</p>
 *
 * <p>중복 삽입은 native upsert가 방어한다. 삽입이 무시된 경우 이벤트는 발행하지 않는다.</p>
 *
 * @since 2026-04-28
 */
@Service
@RequiredArgsConstructor
public class NotificationCommandService implements NotificationCommandPort {

    private final NotificationInsertRepository notificationInsertRepository;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final UuidV7Generator uuidV7Generator;
    private final Clock systemClock;

    /**
     * 인앱 알림을 생성하고 이벤트를 발행한다.
     *
     * <p>중복 키 충돌로 삽입이 무시된 경우 이벤트를 발행하지 않고 {@code Optional.empty()}를 반환한다.</p>
     *
     * @param cmd 알림 생성 커맨드
     * @return 생성된 알림 ID; 중복으로 무시된 경우 empty
     * @throws IllegalArgumentException cmd.payload에 {@code "v"} 키가 포함된 경우
     * @since 2026-04-28
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<NotificationId> createInApp(final CreateInAppCommand cmd) {
        Objects.requireNonNull(cmd, "cmd must not be null");

        final Notification notification = Notification.create(
                this.uuidV7Generator.next(),
                cmd.userId(),
                cmd.type(),
                cmd.title(),
                cmd.body(),
                cmd.linkUrl(),
                cmd.payload(),
                this.systemClock
        );

        return this.notificationInsertRepository.insertOnConflictDoNothing(notification)
                .map(id -> {
                    this.applicationEventPublisher.publishEvent(new NotificationCreatedEvent(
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
                    return new NotificationId(id);
                });
    }
}
