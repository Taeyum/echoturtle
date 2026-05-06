package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgeProgressSnapshot;
import kr.echoturtle.monolithicapp.engagement.application.policy.PointPolicy;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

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

    @Mock
    private Clock systemClock;

    @InjectMocks
    private TurtleExperienceService turtleExperienceService;

    @BeforeEach
    void setUpClock() {
        lenient().when(this.systemClock.instant()).thenReturn(Instant.parse("2026-05-06T00:00:00Z"));
        lenient().when(this.systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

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
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_APPLIED))
                .willReturn(1L);
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_VERIFIED))
                .willReturn(0L);
        given(this.badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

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
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_APPLIED))
                .willReturn(1L);
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_VERIFIED))
                .willReturn(1L);
        given(this.badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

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
        given(this.activityLogRepository.countByUserIdAndActivityType(hostUserId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_APPLIED))
                .willReturn(0L);
        given(this.activityLogRepository.countByUserIdAndActivityType(hostUserId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_VERIFIED))
                .willReturn(0L);
        given(this.badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

        this.turtleExperienceService.awardCitizenHostBonus(raid, 12);

        then(this.notificationProducerPort).should().createPointsEarned(
                raidId,
                hostUserId,
                32,
                "HOST_BONUS_AWARDED"
        );
    }

    @Test
    @DisplayName("첫 레이드 신청 시 첫 참여 배지를 수여한다")
    void awardParticipationApplied_awardsFirstParticipationBadge() {
        final UUID participationId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID badgeId = UUID.randomUUID();
        final Turtle turtle = Turtle.builder().userId(userId).build();
        final Badge badge = Badge.builder()
                .id(badgeId)
                .code("FIRST_PARTICIPATION")
                .title("첫 참여")
                .description("첫 레이드 신청을 완료했어요.")
                .iconUrl("/badges/action/first-cleanup.png")
                .pointThreshold(1)
                .build();

        given(this.pointPolicy.participationApplyReward()).willReturn(5);
        given(this.uuidV7Generator.next()).willReturn(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        given(this.turtleRepository.findById(userId)).willReturn(Optional.of(turtle));
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_APPLIED))
                .willReturn(1L);
        given(this.activityLogRepository.countByUserIdAndActivityType(userId, kr.echoturtle.monolithicapp.engagement.domain.ActivityType.PARTICIPATION_VERIFIED))
                .willReturn(0L);
        given(this.badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class)))
                .willReturn(List.of("FIRST_PARTICIPATION"));
        given(this.badgeRepository.findByCode("FIRST_PARTICIPATION")).willReturn(Optional.of(badge));
        given(this.userBadgeRepository.existsByUserIdAndBadgeId(userId, badgeId)).willReturn(false);

        this.turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.REGISTERED);

        then(this.userBadgeRepository).should().save(any());
    }

    @Test
    @DisplayName("게스트 참여는 배지와 포인트를 지급하지 않는다")
    void awardParticipationApplied_skipsGuestActor() {
        final UUID participationId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();

        this.turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.GUEST);

        then(this.pointPolicy).should(never()).participationApplyReward();
        then(this.userBadgeRepository).shouldHaveNoInteractions();
        then(this.notificationProducerPort).shouldHaveNoInteractions();
    }
}
