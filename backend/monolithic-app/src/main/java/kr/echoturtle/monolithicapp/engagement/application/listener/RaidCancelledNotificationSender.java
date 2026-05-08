package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 레이드 취소 알림을 사용자 단위로 발송하는 서비스.
 *
 * <p>사용자 1명당 {@code REQUIRES_NEW(timeout=5)} 트랜잭션을 열어 발송한다.
 * 한 명 실패가 다른 사용자 알림을 롤백시키지 않는다 (ADR-986 패턴).</p>
 *
 * @since 2026-05-08
 */
@Service
@RequiredArgsConstructor
public class RaidCancelledNotificationSender {

    private final NotificationProducerPort notificationProducerPort;

    /**
     * 레이드 취소 알림을 단일 사용자에게 발송한다.
     *
     * @param raidId 취소된 레이드 ID
     * @param userId 알림 수신자 사용자 ID
     * @since 2026-05-08
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 5)
    public void send(final UUID raidId, final UUID userId) {
        this.notificationProducerPort.createRaidCancelled(raidId, userId);
    }
}
