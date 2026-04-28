package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.port.CreateInAppCommand;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationCommandPort;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 알림 producer facade 구현체.
 *
 * <p>외부 도메인은 {@link NotificationProducerPort} 인터페이스만 의존한다.
 * 이 클래스를 직접 import하는 것은 금지된다.</p>
 *
 * <p>모든 public 메서드는 {@code PROPAGATION_MANDATORY} 전파를 사용한다.
 * 호출자 트랜잭션이 없으면 즉시
 * {@link org.springframework.transaction.IllegalTransactionStateException}이 발생한다.</p>
 *
 * @since 2026-04-28
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class NotificationProducerService implements NotificationProducerPort {

    private final NotificationCommandPort notificationCommandPort;
    private final NotificationPreferenceService notificationPreferenceService;

    /**
     * 레이드 종료 시점에 참여자에게 알림을 생성한다.
     *
     * <p>토글이 off인 경우 알림을 생성하지 않는다.</p>
     *
     * @param raidId            종료된 레이드 ID
     * @param participantUserId 알림 수신 대상 참여자 사용자 ID
     * @since 2026-04-28
     */
    @Override
    public void createRaidEnd(final UUID raidId, final UUID participantUserId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(participantUserId, "participantUserId must not be null");

        if (!this.notificationPreferenceService.isRaidEndEnabled(participantUserId)) {
            log.debug("레이드 종료 알림 스킵 (토글 off): userId={}, raidId={}", participantUserId, raidId);
            return;
        }

        final CreateInAppCommand cmd = new CreateInAppCommand(
                participantUserId,
                NotificationType.RAID_END,
                "레이드 종료",
                "참여하신 레이드가 종료되었습니다.",
                "/raids/" + raidId,
                Map.of("raidId", raidId.toString())
        );

        this.notificationCommandPort.createInApp(cmd);
    }

    /**
     * 포인트 적립 시점에 사용자에게 알림을 생성한다.
     *
     * <p>토글이 off인 경우 알림을 생성하지 않는다.</p>
     *
     * @param raidId       적립의 기준이 된 레이드 ID
     * @param userId       알림 수신 대상 사용자 ID
     * @param earnedPoints 적립된 포인트 수
     * @param source       적립 출처 식별자
     * @since 2026-04-28
     */
    @Override
    public void createPointsEarned(final UUID raidId, final UUID userId, final int earnedPoints, final String source) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(source, "source must not be null");

        if (!this.notificationPreferenceService.isPointsEarnedEnabled(userId)) {
            log.debug("포인트 적립 알림 스킵 (토글 off): userId={}, raidId={}", userId, raidId);
            return;
        }

        final CreateInAppCommand cmd = new CreateInAppCommand(
                userId,
                NotificationType.POINTS_EARNED,
                "포인트 적립",
                earnedPoints + "P가 적립되었습니다.",
                "/me/points",
                Map.of("raidId", raidId.toString(), "earnedPoints", earnedPoints, "source", source)
        );

        this.notificationCommandPort.createInApp(cmd);
    }
}
