package kr.echoturtle.notification.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.notification.api.dto.NotificationPreferencePatchRequest;
import kr.echoturtle.notification.application.event.NotificationPreferenceUpdatedEvent;
import kr.echoturtle.notification.application.port.NotificationProducerPort;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.domain.NotificationPreference;
import kr.echoturtle.notification.domain.NotificationType;
import kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceRepository;
import kr.echoturtle.notification.infrastructure.persistence.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notification 도메인 쓰기(Command) 유스케이스를 처리한다.
 *
 * <p>{@link NotificationProducerPort}를 구현하여 외부 도메인(engagement, chat 등)이
 * 알림 생성을 요청할 수 있다.
 * 수신자의 알림 수신 설정을 확인하여 비활성화된 유형은 생성을 건너뛴다.</p>
 *
 * <p>fan-out 경로의 중복 알림 생성을 방지하기 위해 {@code envelopeId} 기반
 * (envelope_id, recipient_id, notification_type) unique constraint 를 사용한다.
 * 사전 {@code existsBy} check 로 대부분의 재배달 dedup hit 을 unique violation 전에 차단해
 * JPA EntityManager 가 transaction 을 rollback-only 로 마킹하는 것을 회피한다.
 * race window 에서 발생한 unique violation 은 그대로 propagate 되어 Kafka 재배달이 흡수한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationCommandService implements NotificationProducerPort {

    private static final String DEDUP_SKIP_METRIC = "notification_dedup_skip_total";
    private static final String PREFERENCE_SOURCE = "/turtle/user-service";

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UuidV7Generator uuidV7Generator;
    private final MeterRegistry meterRegistry;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * {@inheritDoc}
     *
     * <p>수신자의 알림 수신 설정이 없으면 기본값(모두 활성)으로 생성한다.
     * 사전 {@code existsBy} check 로 동일 (envelopeId, recipientId, notificationType) 조합의
     * 알림이 이미 존재하면 {@code notification_dedup_skip_total} 메트릭을 증가시키고 silent return 한다.
     * race window 에서 사전 check 가 miss 후 INSERT 시 unique violation 이 발생하면
     * 예외를 propagate 하여 Kafka 재배달 시 사전 check 가 hit 하도록 한다.</p>
     */
    @Override
    @Transactional
    public void produce(
            UUID envelopeId,
            UUID recipientId,
            NotificationType notificationType,
            String title,
            String body,
            String actionUrl) {
        Objects.requireNonNull(envelopeId, "envelopeId must not be null");
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(body, "body must not be null");

        NotificationPreference preference = this.preferenceRepository.findByUserId(recipientId)
            .orElseGet(() -> {
                NotificationPreference defaultPref = NotificationPreference.createDefault(recipientId);
                return this.preferenceRepository.save(defaultPref);
            });

        if (!preference.isEnabledFor(notificationType)) {
            log.debug("알림 수신 설정 비활성화: recipientId={}, type={}", recipientId, notificationType);
            return;
        }

        // 사전 dedup check — 대부분의 Kafka 재배달은 여기서 차단된다.
        // unique constraint violation 으로 INSERT 가 실패하면 JPA EntityManager 가 transaction 을
        // rollback-only 로 마킹해 외부 caller 가 UnexpectedRollbackException 을 받게 되므로,
        // catch + return 패턴은 안전하지 않다. 사전 existsBy 로 대부분의 케이스를 차단하고,
        // race window 의 unique violation 은 DataIntegrityViolationException 으로 propagate 시켜
        // Kafka DefaultErrorHandler 의 재배달로 흡수한다 (다음 재배달 시 사전 check 가 hit).
        if (this.notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                envelopeId, recipientId, notificationType)) {
            Counter.builder(DEDUP_SKIP_METRIC)
                .tag("type", notificationType.name())
                .register(this.meterRegistry)
                .increment();
            log.info("이미 생성된 알림 — dedup skip: envelopeId={}, recipientId={}, type={}",
                envelopeId, recipientId, notificationType);
            return;
        }

        UUID id = this.uuidV7Generator.next();
        Notification notification = Notification.create(id, envelopeId, recipientId, notificationType, title, body, actionUrl);
        this.notificationRepository.save(notification);
        log.info("알림 생성: id={}, envelopeId={}, recipientId={}, type={}", id, envelopeId, recipientId, notificationType);
    }

    /**
     * 알림 단건을 읽음 처리한다.
     *
     * @param notificationId 알림 ID
     * @param requesterId    요청자 사용자 ID (권한 검증용)
     * @throws IllegalArgumentException 알림이 없거나 요청자가 수신자가 아닌 경우
     */
    @Transactional
    public void markRead(UUID notificationId, UUID requesterId) {
        Objects.requireNonNull(notificationId, "notificationId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        Notification notification = this.notificationRepository.findById(notificationId)
            .orElseThrow(() -> new IllegalArgumentException("알림을 찾을 수 없습니다: " + notificationId));

        if (!notification.getRecipientId().equals(requesterId)) {
            throw new IllegalArgumentException("알림 수신자가 아닙니다.");
        }
        notification.markRead();
    }

    /**
     * 알림 단건을 읽음 처리하고 이미 읽음 여부를 반환한다.
     *
     * <p>monolith contract 호환: 이미 읽음 처리된 알림이면 {@code alreadyRead=true}로 멱등 응답한다.</p>
     *
     * @param notificationId 알림 ID
     * @param requesterId    요청자 사용자 ID
     * @return 이미 읽음 상태였으면 {@code true}
     * @throws IllegalArgumentException 알림이 없거나 요청자가 수신자가 아닌 경우
     */
    @Transactional
    public boolean markReadIdempotent(UUID notificationId, UUID requesterId) {
        Objects.requireNonNull(notificationId, "notificationId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        Notification notification = this.notificationRepository.findById(notificationId)
            .orElseThrow(() -> new IllegalArgumentException("알림을 찾을 수 없습니다: " + notificationId));

        if (!notification.getRecipientId().equals(requesterId)) {
            throw new IllegalArgumentException("알림 수신자가 아닙니다.");
        }
        boolean alreadyRead = notification.isRead();
        notification.markRead();
        return alreadyRead;
    }

    /**
     * 요청자의 모든 읽지 않은 알림을 일괄 읽음 처리한다.
     *
     * <p>Bulk update를 사용하여 단일 쿼리로 처리한다.</p>
     *
     * @param requesterId 요청자 사용자 ID
     * @return 변경된 알림 수
     */
    @Transactional
    public int markAllRead(UUID requesterId) {
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        int count = this.notificationRepository.markAllReadByRecipientId(requesterId);
        log.info("전체 읽음 처리: userId={}, count={}", requesterId, count);
        return count;
    }

    /**
     * 알림 수신 설정을 부분 변경하고 projection 이벤트를 1회 발행한다.
     *
     * <p>요청에 포함된 non-null 필드만 도메인에 반영하고, 단일 transaction 안에서
     * full snapshot Outbox row 1건을 INSERT 한다. 다중 필드 patch 시에도 항상
     * 1 tx + 1 event 보장하여 중간 snapshot event 분해 / 부분 반영 risk 를 차단한다.
     * 모든 필드가 {@code null} 이면 도메인 변경 없이 현재 snapshot 만 발행한다.</p>
     *
     * @param userId  사용자 ID
     * @param request partial PATCH 요청 ({@code null} 필드는 변경하지 않음)
     */
    @Transactional
    public void patchPreference(UUID userId, NotificationPreferencePatchRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        NotificationPreference pref = getOrCreatePreference(userId);

        if (request.raidEventsEnabled() != null) {
            pref.updateRaidEvents(request.raidEventsEnabled());
        }
        if (request.chatEventsEnabled() != null) {
            pref.updateChatEvents(request.chatEventsEnabled());
        }
        if (request.systemEnabled() != null) {
            pref.updateSystem(request.systemEnabled());
        }
        if (request.webPushEnabled() != null) {
            pref.updateWebPush(request.webPushEnabled());
        }

        publishPreferenceUpdated(pref);
    }

    /**
     * NotificationPreference 변경 후 full snapshot projection Outbox row 를 삽입한다.
     *
     * <p>호출자의 도메인 트랜잭션 안에서 실행된다. relay 스케줄러가 Kafka 발행까지 at-least-once 보장.</p>
     *
     * @param pref 변경 후 NotificationPreference (full snapshot)
     */
    private void publishPreferenceUpdated(NotificationPreference pref) {
        NotificationPreferenceUpdatedEvent payload = new NotificationPreferenceUpdatedEvent(
            pref.getUserId(),
            pref.isRaidEventsEnabled(),
            pref.isChatEventsEnabled(),
            pref.isSystemEnabled(),
            pref.isWebPushEnabled(),
            OffsetDateTime.now(this.clock)
        );
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
            this.uuidV7Generator.next().toString(),
            PREFERENCE_SOURCE,
            TurtleEventTypes.NOTIFICATION_PREFERENCE_UPDATED_V1,
            OffsetDateTime.now(this.clock),
            payload
        );
        this.outboxPublisher.publish(
            "NotificationPreference",
            pref.getUserId().toString(),
            TurtleTopics.NOTIFICATION_PREFERENCE_UPDATED_V1,
            envelope,
            pref.getUserId().toString(),
            null,
            null
        );
        log.debug("preference projection Outbox 저장: userId={}", pref.getUserId());
    }

    private NotificationPreference getOrCreatePreference(UUID userId) {
        return this.preferenceRepository.findByUserId(userId)
            .orElseGet(() -> this.preferenceRepository.save(NotificationPreference.createDefault(userId)));
    }
}
