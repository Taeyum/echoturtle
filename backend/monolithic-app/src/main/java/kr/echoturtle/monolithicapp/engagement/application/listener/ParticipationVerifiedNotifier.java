package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.application.TurtleExperienceService;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.event.ParticipationVerifiedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * QR 인증 완료 후 알림 발송 및 경험치 적립을 처리하는 리스너.
 *
 * <p>AFTER_COMMIT phase + {@code @Async}로 동작하여 인증 API 응답 지연을 방지한다.</p>
 * <p>알림 발송은 {@link ParticipationVerifiedNotificationSender}에 위임하여 Sender 빈(proxy)을 통해
 * {@code REQUIRES_NEW(timeout=5)} 트랜잭션 격리를 보장한다 (ADR-986 패턴).</p>
 * <p>경험치 적립은 {@code REQUIRES_NEW(timeout=30)} 독립 트랜잭션으로 처리한다.</p>
 *
 * @since 2026-05-08
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ParticipationVerifiedNotifier {

    private final ParticipationVerifiedNotificationSender participationVerifiedNotificationSender;
    private final TurtleExperienceService turtleExperienceService;

    /**
     * QR 인증 완료 이벤트를 수신하여 알림 발송 및 경험치를 적립한다.
     *
     * <p>알림과 경험치 적립은 각각 격리된 트랜잭션에서 처리한다.
     * REGISTERED 계정에만 경험치를 적립한다.</p>
     *
     * @param event QR 인증 완료 이벤트
     * @since 2026-05-08
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onParticipationVerified(final ParticipationVerifiedEvent event) {
        try {
            this.participationVerifiedNotificationSender.send(
                    event.participationId(),
                    event.raidId(),
                    event.userId()
            );
        } catch (RuntimeException e) {
            log.warn("participation approved notification failed: participationId={}, userId={}",
                    event.participationId(), event.userId(), e);
        }
        if (event.actorStateAtCreation() == ActorState.REGISTERED) {
            this.awardExperience(event);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 30)
    protected void awardExperience(final ParticipationVerifiedEvent event) {
        try {
            this.turtleExperienceService.awardParticipationVerified(
                    event.participationId(),
                    event.raidId(),
                    event.userId(),
                    event.actorStateAtCreation()
            );
        } catch (RuntimeException e) {
            log.warn("participation verified experience award failed: participationId={}, userId={}",
                    event.participationId(), event.userId(), e);
        }
    }
}
