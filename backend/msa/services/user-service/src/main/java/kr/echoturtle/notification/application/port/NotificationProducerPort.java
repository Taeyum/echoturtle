package kr.echoturtle.notification.application.port;

import java.util.UUID;
import kr.echoturtle.notification.domain.NotificationType;

/**
 * 다른 도메인이 알림 생성을 요청하는 포트 인터페이스.
 *
 * <p>engagement, chat 등 외부 도메인이 이 포트를 통해 알림 생성을 요청한다.
 * notification 내부(domain/infrastructure/service)에 직접 의존하지 않고
 * 이 포트만 사용한다 (ArchUnit Rule 2 enforced).</p>
 *
 * @since 2026-05-10
 */
public interface NotificationProducerPort {

    /**
     * 알림을 생성하고 수신자에게 전달한다.
     *
     * <p>수신자의 알림 수신 설정을 확인하여 비활성화된 유형은 생성하지 않는다.
     * 수신 설정이 없는 사용자는 기본값(모두 활성)으로 처리한다.</p>
     *
     * <p>{@code envelopeId} 는 CloudEvent envelope id 로 (envelope_id, recipient_id, notification_type)
     * unique constraint 와 결합하여 fan-out 경로의 중복 알림 생성을 방지한다.
     * 동일 envelope id 로 이미 생성된 알림이 있으면 {@code DataIntegrityViolationException} 이
     * 발생하며 구현체는 이를 silent skip 해야 한다.</p>
     *
     * @param envelopeId       CloudEvent envelope id (dedup key)
     * @param recipientId      수신자 사용자 ID
     * @param notificationType 알림 유형
     * @param title            알림 제목
     * @param body             알림 본문
     * @param actionUrl        클릭 시 이동할 URL (null 허용)
     */
    void produce(
            UUID envelopeId,
            UUID recipientId,
            NotificationType notificationType,
            String title,
            String body,
            String actionUrl);
}
