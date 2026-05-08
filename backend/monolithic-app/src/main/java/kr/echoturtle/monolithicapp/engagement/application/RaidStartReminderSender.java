package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 레이드 시작 리마인더 알림을 사용자 단위로 발송하는 서비스.
 *
 * <p>{@code RaidStartReminderService}의 self-invocation 을 차단하기 위해 별도 빈으로 분리한다.</p>
 * <p>사용자 1명당 {@code REQUIRES_NEW(timeout=5)} 트랜잭션을 열어 발송하므로
 * 한 명 실패가 다른 사용자 알림을 롤백시키지 않는다.</p>
 *
 * @since 2026-05-08
 */
@Service
@RequiredArgsConstructor
public class RaidStartReminderSender {

    private final NotificationProducerPort notificationProducerPort;

    /**
     * 레이드 시작 리마인더 알림을 단일 사용자에게 발송한다.
     *
     * @param raidId        레이드 ID
     * @param userId        알림 수신자 사용자 ID
     * @param reminderHours 리마인더 구간 (시간 단위)
     * @since 2026-05-08
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 5)
    public void send(final UUID raidId, final UUID userId, final int reminderHours) {
        this.notificationProducerPort.createRaidStartReminder(raidId, userId, reminderHours);
    }
}
