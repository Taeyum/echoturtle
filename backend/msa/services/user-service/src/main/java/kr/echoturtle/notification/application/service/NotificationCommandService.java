package kr.echoturtle.notification.application.service;

import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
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
 * @since 2026-05-10
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationCommandService implements NotificationProducerPort {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * {@inheritDoc}
     *
     * <p>수신자의 알림 수신 설정이 없으면 기본값(모두 활성)으로 생성한다.</p>
     */
    @Override
    @Transactional
    public void produce(
            UUID recipientId,
            NotificationType notificationType,
            String title,
            String body,
            String actionUrl) {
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

        UUID id = this.uuidV7Generator.next();
        Notification notification = Notification.create(id, recipientId, notificationType, title, body, actionUrl);
        this.notificationRepository.save(notification);
        log.info("알림 생성: id={}, recipientId={}, type={}", id, recipientId, notificationType);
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
     * 알림 수신 설정을 갱신한다.
     *
     * @param userId              사용자 ID
     * @param raidEventsEnabled   레이드 이벤트 수신 여부
     * @param chatEventsEnabled   채팅 이벤트 수신 여부
     * @param systemEnabled       시스템 알림 수신 여부
     * @return 갱신된 {@link NotificationPreference}
     */
    @Transactional
    public NotificationPreference updatePreference(
            UUID userId,
            boolean raidEventsEnabled,
            boolean chatEventsEnabled,
            boolean systemEnabled) {
        Objects.requireNonNull(userId, "userId must not be null");

        NotificationPreference pref = this.preferenceRepository.findByUserId(userId)
            .orElseGet(() -> NotificationPreference.createDefault(userId));

        pref.updateRaidEvents(raidEventsEnabled);
        pref.updateChatEvents(chatEventsEnabled);
        pref.updateSystem(systemEnabled);
        return this.preferenceRepository.save(pref);
    }
}
