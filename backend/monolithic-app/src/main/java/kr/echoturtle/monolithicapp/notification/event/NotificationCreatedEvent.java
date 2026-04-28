package kr.echoturtle.monolithicapp.notification.event;

import kr.echoturtle.monolithicapp.notification.domain.Notification;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import org.slf4j.MDC;

import java.util.UUID;

/**
 * 알림 생성 완료 이벤트 — ApplicationEventPublisher를 통해 발행된다.
 *
 * <p>traceId는 MDC에서 추출하며, MDC에 값이 없으면 null이다.</p>
 *
 * @param notificationId 생성된 알림 ID
 * @param userId         수신자 사용자 ID
 * @param type           알림 유형
 * @param dedupKey       중복 제거 키 (nullable)
 * @param traceId        분산 추적 ID (nullable)
 * @since 2026-04-28
 */
public record NotificationCreatedEvent(
        UUID notificationId,
        UUID userId,
        NotificationType type,
        String dedupKey,
        String traceId
) {

    /**
     * Notification 엔티티로부터 이벤트 인스턴스를 생성한다.
     *
     * @param notification 알림 엔티티
     * @return NotificationCreatedEvent 인스턴스
     * @since 2026-04-28
     */
    public static NotificationCreatedEvent from(final Notification notification) {
        return new NotificationCreatedEvent(
                notification.getId(),
                notification.getUserId(),
                notification.getType(),
                notification.getDedupKey(),
                MDC.get("traceId")
        );
    }
}
