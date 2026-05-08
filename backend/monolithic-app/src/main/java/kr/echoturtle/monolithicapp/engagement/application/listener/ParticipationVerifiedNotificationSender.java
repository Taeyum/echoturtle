package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * QR 인증 완료 알림을 사용자 단위로 발송하는 서비스.
 *
 * <p>{@code REQUIRES_NEW(timeout=5)} 트랜잭션으로 발송하여 알림 실패가
 * 인증 트랜잭션을 롤백시키지 않는다 (ADR-986 패턴).</p>
 *
 * @since 2026-05-08
 */
@Service
@RequiredArgsConstructor
public class ParticipationVerifiedNotificationSender {

    private final NotificationProducerPort notificationProducerPort;

    /**
     * QR 인증 완료 알림을 단일 사용자에게 발송한다.
     *
     * @param participationId 인증 완료된 참여 ID
     * @param raidId          레이드 ID
     * @param userId          알림 수신자 사용자 ID
     * @since 2026-05-08
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 5)
    public void send(final UUID participationId, final UUID raidId, final UUID userId) {
        this.notificationProducerPort.createParticipationApproved(participationId, raidId, userId);
    }
}
