package kr.echoturtle.monolithicapp.notification.integration._support;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 알림 producer 통합 테스트 전용 facade.
 *
 * <p>{@link NotificationProducerPort} 구현체는 {@code PROPAGATION_MANDATORY}를 사용하므로
 * 테스트 코드에서 직접 호출하려면 활성 트랜잭션이 필요하다.
 * 이 Bean이 {@code @Transactional}로 트랜잭션을 열어 MANDATORY 요건을 충족시킨다.</p>
 *
 * @since 2026-04-28
 */
@Component
@RequiredArgsConstructor
public class NotificationProducerTestFacade {

    private final NotificationProducerPort notificationProducerPort;

    /**
     * 동일 (raidId, participantUserId) 조합으로 {@code createRaidEnd}를 두 번 호출한다.
     *
     * <p>두 호출은 하나의 트랜잭션 안에서 실행된다. 구현체의 native upsert가
     * 중복 삽입을 {@code ON CONFLICT DO NOTHING}으로 방어하므로 row는 정확히 1개여야 한다.</p>
     *
     * @param raidId            레이드 ID
     * @param participantUserId 참여자 사용자 ID
     */
    @Transactional
    public void callCreateRaidEndTwice(final UUID raidId, final UUID participantUserId) {
        this.notificationProducerPort.createRaidEnd(raidId, participantUserId);
        this.notificationProducerPort.createRaidEnd(raidId, participantUserId);
    }
}
