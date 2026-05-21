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

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class NotificationProducerService implements NotificationProducerPort {

    private final NotificationCommandPort notificationCommandPort;
    private final NotificationPreferenceService notificationPreferenceService;

    @Override
    public void createRaidStartReminder(final UUID raidId, final UUID participantUserId, final int reminderHours) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(participantUserId, "participantUserId must not be null");

        if (!this.notificationPreferenceService.isRaidStartEnabled(participantUserId)) {
            log.debug("skip raid start reminder notification because preference is off: userId={}, raidId={}, reminderHours={}",
                    participantUserId, raidId, reminderHours);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                participantUserId,
                NotificationType.RAID_START_REMINDER,
                "레이드 시작 안내",
                "참여한 레이드가 " + reminderHours + "시간 뒤에 시작됩니다.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString(), "reminderHours", reminderHours)
        ));
    }

    @Override
    public void createRaidStart(final UUID raidId, final UUID participantUserId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(participantUserId, "participantUserId must not be null");

        if (!this.notificationPreferenceService.isRaidStartEnabled(participantUserId)) {
            log.debug("skip raid start notification because preference is off: userId={}, raidId={}",
                    participantUserId, raidId);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                participantUserId,
                NotificationType.RAID_START,
                "레이드가 시작됐어요",
                "참여한 레이드가 시작되었습니다. 레이드 페이지에서 계속 진행해 주세요.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString())
        ));
    }

    @Override
    public void createRaidEnd(final UUID raidId, final UUID participantUserId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(participantUserId, "participantUserId must not be null");

        if (!this.notificationPreferenceService.isRaidEndEnabled(participantUserId)) {
            log.debug("skip raid end notification because preference is off: userId={}, raidId={}",
                    participantUserId, raidId);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                participantUserId,
                NotificationType.RAID_END,
                "레이드가 종료됐어요",
                "참여한 레이드가 종료되었습니다. 결과를 확인해 보세요.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString())
        ));
    }

    @Override
    public void createRaidCancelled(final UUID raidId, final UUID participantUserId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(participantUserId, "participantUserId must not be null");

        if (!this.notificationPreferenceService.isRaidCancelledEnabled(participantUserId)) {
            log.debug("skip raid cancelled notification because preference is off: userId={}, raidId={}",
                    participantUserId, raidId);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                participantUserId,
                NotificationType.RAID_CANCELLED,
                "레이드가 취소됐어요",
                "참여한 레이드가 취소되었습니다.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString())
        ));
    }

    @Override
    public void createParticipationApproved(final UUID participationId, final UUID raidId, final UUID userId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        if (!this.notificationPreferenceService.isParticipationApprovedEnabled(userId)) {
            log.debug("skip participation approved notification because preference is off: userId={}, participationId={}",
                    userId, participationId);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                userId,
                NotificationType.PARTICIPATION_APPROVED,
                "참여가 승인됐어요",
                "레이드 참여가 인증되었습니다.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString(), "participationId", participationId.toString())
        ));
    }

    @Override
    public void createPointsEarned(final UUID raidId, final UUID userId, final int earnedPoints, final String source) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(source, "source must not be null");

        if (!this.notificationPreferenceService.isPointsEarnedEnabled(userId)) {
            log.debug("skip points earned notification because preference is off: userId={}, raidId={}",
                    userId, raidId);
            return;
        }

        this.notificationCommandPort.createInApp(new CreateInAppCommand(
                userId,
                NotificationType.POINTS_EARNED,
                "포인트가 적립됐어요",
                earnedPoints + "P가 적립되었습니다.",
                "/raid/" + raidId,
                Map.of("raidId", raidId.toString(), "earnedPoints", earnedPoints, "source", source)
        ));
    }
}
