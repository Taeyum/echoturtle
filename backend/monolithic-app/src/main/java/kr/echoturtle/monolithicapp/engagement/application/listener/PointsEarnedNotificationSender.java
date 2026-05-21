package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 포인트 적립 알림을 사용자 단위로 발송하는 서비스.
 *
 * <p>{@code REQUIRES_NEW(timeout=5)} 트랜잭션으로 발송하여 알림 실패가
 * 포인트 적립 트랜잭션을 롤백시키지 않는다 (ADR-986 패턴).</p>
 *
 * @since 2026-05-08
 */
@Service
@RequiredArgsConstructor
public class PointsEarnedNotificationSender {

    private final NotificationProducerPort notificationProducerPort;

    /**
     * 포인트 적립 알림을 단일 사용자에게 발송한다.
     *
     * @param raidId       적립의 기준이 된 레이드 ID
     * @param userId       알림 수신 대상 사용자 ID
     * @param earnedPoints 적립된 포인트 수
     * @param source       적립 출처 식별자
     * @since 2026-05-08
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 5)
    public void send(final UUID raidId, final UUID userId, final int earnedPoints, final String source) {
        this.notificationProducerPort.createPointsEarned(raidId, userId, earnedPoints, source);
    }
}
