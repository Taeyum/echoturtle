package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgeProgressSnapshot;
import kr.echoturtle.monolithicapp.engagement.application.policy.PointPolicy;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.event.PointsEarnedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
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
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private Clock systemClock;

    @InjectMocks
    private TurtleExperienceService turtleExperienceService;

    @BeforeEach
    void setUpClock() {
        lenient().when(this.systemClock.instant()).thenReturn(Instant.parse("2026-05-06T00:00:00Z"));
        lenient().when(this.systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Nested
    @DisplayName("awardParticipationApplied")
    class AwardParticipationApplied {

        @Test
        @DisplayName("REGISTERED 계정은 포인트 적립 후 PointsEarnedEvent를 발행한다")
        void registeredActor_publishesPointsEarnedEvent() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            given(pointPolicy.participationApplyReward()).willReturn(5);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(turtleRepository.findByIdForUpdate(userId)).willReturn(Optional.of(turtle));
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED)).willReturn(1L);
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED)).willReturn(0L);
            given(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

            turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.REGISTERED);

            final ArgumentCaptor<PointsEarnedEvent> captor = ArgumentCaptor.forClass(PointsEarnedEvent.class);
            then(eventPublisher).should().publishEvent(captor.capture());
            final PointsEarnedEvent event = captor.getValue();
            assertThat(event.raidId()).isEqualTo(raidId);
            assertThat(event.userId()).isEqualTo(userId);
            assertThat(event.earnedPoints()).isEqualTo(5);
            assertThat(event.source()).isEqualTo("PARTICIPATION_APPLIED");
        }

        @Test
        @DisplayName("GUEST 계정은 포인트·뱃지·이벤트를 발행하지 않는다")
        void guestActor_skipsAll() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();

            turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.GUEST);

            then(pointPolicy).should(never()).participationApplyReward();
            then(userBadgeRepository).shouldHaveNoInteractions();
            then(eventPublisher).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("awardParticipationVerified")
    class AwardParticipationVerified {

        @Test
        @DisplayName("QR 인증 경험치 지급 시 PointsEarnedEvent를 발행한다")
        void registeredActor_publishesPointsEarnedEvent() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            given(pointPolicy.participationVerifyReward()).willReturn(20);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(turtleRepository.findByIdForUpdate(userId)).willReturn(Optional.of(turtle));
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED)).willReturn(1L);
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED)).willReturn(1L);
            given(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

            turtleExperienceService.awardParticipationVerified(participationId, raidId, userId, ActorState.REGISTERED);

            final ArgumentCaptor<PointsEarnedEvent> captor = ArgumentCaptor.forClass(PointsEarnedEvent.class);
            then(eventPublisher).should().publishEvent(captor.capture());
            assertThat(captor.getValue().earnedPoints()).isEqualTo(20);
            assertThat(captor.getValue().source()).isEqualTo("PARTICIPATION_VERIFIED");
        }
    }

    @Nested
    @DisplayName("awardCitizenHostBonus")
    class AwardCitizenHostBonus {

        @Test
        @DisplayName("주최자 보너스 지급 시 PointsEarnedEvent를 발행한다")
        void hostBonus_publishesPointsEarnedEvent() {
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

            given(pointPolicy.calculateCitizenHostBonus(12)).willReturn(32);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(turtleRepository.findByIdForUpdate(hostUserId)).willReturn(Optional.of(turtle));
            given(activityLogRepository.countByUserIdAndActivityType(hostUserId, ActivityType.PARTICIPATION_APPLIED)).willReturn(0L);
            given(activityLogRepository.countByUserIdAndActivityType(hostUserId, ActivityType.PARTICIPATION_VERIFIED)).willReturn(0L);
            given(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of());

            turtleExperienceService.awardCitizenHostBonus(raid, 12);

            final ArgumentCaptor<PointsEarnedEvent> captor = ArgumentCaptor.forClass(PointsEarnedEvent.class);
            then(eventPublisher).should().publishEvent(captor.capture());
            assertThat(captor.getValue().earnedPoints()).isEqualTo(32);
            assertThat(captor.getValue().source()).isEqualTo("HOST_BONUS_AWARDED");
        }
    }

    @Nested
    @DisplayName("뱃지 수여 — IN 쿼리 일괄 조회")
    class BadgeAward {

        @Test
        @DisplayName("뱃지 정책 평가 시 IN 쿼리로 뱃지를 일괄 조회한다")
        void usesInQueryForBadgeLookup() {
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

            given(pointPolicy.participationApplyReward()).willReturn(5);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
            given(turtleRepository.findByIdForUpdate(userId)).willReturn(Optional.of(turtle));
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED)).willReturn(1L);
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED)).willReturn(0L);
            given(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of("FIRST_PARTICIPATION"));
            given(badgeRepository.findByCodeIn(List.of("FIRST_PARTICIPATION"))).willReturn(List.of(badge));
            given(userBadgeRepository.findByUserIdAndBadgeIdIn(userId, List.of(badgeId))).willReturn(List.of());

            turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.REGISTERED);

            then(badgeRepository).should().findByCodeIn(List.of("FIRST_PARTICIPATION"));
            then(userBadgeRepository).should().findByUserIdAndBadgeIdIn(userId, List.of(badgeId));
            then(userBadgeRepository).should(never()).existsByUserIdAndBadgeId(any(), any());
            then(userBadgeRepository).should().save(any());
        }

        @Test
        @DisplayName("이미 보유한 뱃지는 중복 수여하지 않는다")
        void skipsAlreadyOwnedBadge() {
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
            final kr.echoturtle.monolithicapp.engagement.domain.UserBadge existingUserBadge =
                    kr.echoturtle.monolithicapp.engagement.domain.UserBadge.builder()
                            .id(UUID.randomUUID())
                            .userId(userId)
                            .badgeId(badgeId)
                            .build();

            given(pointPolicy.participationApplyReward()).willReturn(5);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(turtleRepository.findByIdForUpdate(userId)).willReturn(Optional.of(turtle));
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED)).willReturn(1L);
            given(activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED)).willReturn(0L);
            given(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).willReturn(List.of("FIRST_PARTICIPATION"));
            given(badgeRepository.findByCodeIn(List.of("FIRST_PARTICIPATION"))).willReturn(List.of(badge));
            given(userBadgeRepository.findByUserIdAndBadgeIdIn(userId, List.of(badgeId))).willReturn(List.of(existingUserBadge));

            turtleExperienceService.awardParticipationApplied(participationId, raidId, userId, ActorState.REGISTERED);

            then(userBadgeRepository).should(never()).save(any());
        }
    }
}
