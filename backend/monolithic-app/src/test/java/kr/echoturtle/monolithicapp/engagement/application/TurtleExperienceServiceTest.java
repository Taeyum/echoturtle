package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.engagement.application.policy.PointPolicy;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class TurtleExperienceServiceTest {

    @Mock
    private TurtleRepository turtleRepository;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private BadgeRepository badgeRepository;

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private PointPolicy pointPolicy;

    @Mock
    private BadgePolicy badgePolicy;

    @Mock
    private NotificationProducerPort notificationProducerPort;

    @InjectMocks
    private TurtleExperienceService turtleExperienceService;

    @Test
    @DisplayName("참여 신청 경험치 지급 시 포인트 적립 알림을 생성한다")
    void awardParticipationApplied_createsPointsEarnedNotification() {
        final UUID participationId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final Turtle turtle = Turtle.builder().userId(userId).build();

        given(this.pointPolicy.participationApplyReward()).willReturn(5);
        given(this.uuidV7Generator.next()).willReturn(UUID.randomUUID());
        given(this.turtleRepository.findById(userId)).willReturn(Optional.of(turtle));
        given(this.badgePolicy.evaluateBadgesToAward(any(Integer.class))).willReturn(List.of());

        this.turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.REGISTERED);

        then(this.notificationProducerPort).should().createPointsEarned(
                raidId,
                userId,
                5,
                "PARTICIPATION_APPLIED"
        );
    }

    @Test
    @DisplayName("QR 인증 경험치 지급 시 포인트 적립 알림을 생성한다")
    void awardParticipationVerified_createsPointsEarnedNotification() {
        final UUID participationId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final Turtle turtle = Turtle.builder().userId(userId).build();

        given(this.pointPolicy.participationVerifyReward()).willReturn(20);
        given(this.uuidV7Generator.next()).willReturn(UUID.randomUUID());
        given(this.turtleRepository.findById(userId)).willReturn(Optional.of(turtle));
        given(this.badgePolicy.evaluateBadgesToAward(any(Integer.class))).willReturn(List.of());

        this.turtleExperienceService.awardParticipationVerified(participationId, raidId, userId, ActorState.REGISTERED);

        then(this.notificationProducerPort).should().createPointsEarned(
                raidId,
                userId,
                20,
                "PARTICIPATION_VERIFIED"
        );
    }

    @Test
    @DisplayName("주최자 보너스 지급 시 포인트 적립 알림을 생성한다")
    void awardCitizenHostBonus_createsPointsEarnedNotification() {
        final UUID raidId = UUID.randomUUID();
        final UUID hostUserId = UUID.randomUUID();
        final Turtle turtle = Turtle.builder().userId(hostUserId).build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(hostUserId)
                .title("시민 클린업")
                .scheduledAt(OffsetDateTime.now().minusHours(1))
                .build();

        given(this.pointPolicy.calculateCitizenHostBonus(12)).willReturn(32);
        given(this.uuidV7Generator.next()).willReturn(UUID.randomUUID());
        given(this.turtleRepository.findById(hostUserId)).willReturn(Optional.of(turtle));
        given(this.badgePolicy.evaluateBadgesToAward(any(Integer.class))).willReturn(List.of());

        this.turtleExperienceService.awardCitizenHostBonus(raid, 12);

        then(this.notificationProducerPort).should().createPointsEarned(
                raidId,
                hostUserId,
                32,
                "HOST_BONUS_AWARDED"
        );
    }
}
