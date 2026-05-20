package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.engagement.application.event.BadgeAwardedEvent;
import kr.echoturtle.engagement.application.policy.BadgePolicy;
import kr.echoturtle.engagement.application.policy.BadgeProgressSnapshot;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TurtleStatsService 단위 테스트.
 *
 * <p>포인트 적립, 랭킹 조회, 뱃지 수여 흐름 및 예외 경로를 검증한다.
 * 뱃지 수여는 BadgePolicy 5 축 평가 + 중복 방지 + BADGE_AWARDED 적재까지 포함한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TurtleStatsService 단위 테스트")
class TurtleStatsServiceTest {

    @Mock
    TurtleStatsRepository turtleStatsRepository;

    @Mock
    BadgeRepository badgeRepository;

    @Mock
    UserBadgeRepository userBadgeRepository;

    @Mock
    UuidV7Generator uuidV7Generator;

    @Mock
    EngagementEventPublisher eventPublisher;

    @Mock
    Clock systemClock;

    @Mock
    BadgePolicy badgePolicy;

    @Mock
    ActivityLogRepository activityLogRepository;

    @Mock
    ActivityLogService activityLogService;

    @Mock
    kr.echoturtle.engagement.application.policy.PointPolicy pointPolicy;

    @InjectMocks
    TurtleStatsService turtleStatsService;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID RAID_ID = UUID.randomUUID();

    /** 초기 상태의 TurtleStats 픽스처를 반환한다. */
    private static TurtleStats freshStats() {
        return TurtleStats.builder().userId(USER_ID).build();
    }

    /** 지정 ID와 코드로 뱃지 픽스처를 반환한다. */
    private static Badge badge(final UUID id, final String code) {
        return Badge.builder()
                .id(id)
                .code(code)
                .title("뱃지 " + code)
                .pointThreshold(null)
                .build();
    }

    /** clock mock 설정 헬퍼. */
    private void setupClock() {
        when(systemClock.instant()).thenReturn(Instant.now());
        when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회 및 적립")
    class HappyPath {

        @Test
        @DisplayName("addPoints — TurtleStats 미존재 시 신규 생성 후 포인트를 적립한다")
        void addPoints_noExistingStats_createsAndAddsPoints() {
            // given
            final TurtleStats newStats = freshStats();
            when(turtleStatsRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());
            when(turtleStatsRepository.save(any())).thenReturn(newStats);

            // when
            final TurtleStats result = turtleStatsService.addPoints(USER_ID, 50);

            // then
            assertThat(result.getTotalPoints()).isEqualTo(50);
            assertThat(result.getTotalPickups()).isEqualTo(1);
            verify(turtleStatsRepository).save(any(TurtleStats.class));
        }

        @Test
        @DisplayName("addPoints — 기존 TurtleStats가 있으면 포인트를 누적 업데이트한다")
        void addPoints_existingStats_accumulatesPoints() {
            // given
            final TurtleStats stats = freshStats();
            stats.addPoints(30);
            when(turtleStatsRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(stats));

            // when
            final TurtleStats result = turtleStatsService.addPoints(USER_ID, 20);

            // then
            assertThat(result.getTotalPoints()).isEqualTo(50);
            assertThat(result.getTotalPickups()).isEqualTo(1);
        }

        @Test
        @DisplayName("findTopByPoints — limit=5로 포인트 내림차순 목록을 반환한다")
        void findTopByPoints_limit5_returnsOrderedList() {
            // given
            final TurtleStats s1 = freshStats();
            final TurtleStats s2 = TurtleStats.builder().userId(UUID.randomUUID()).build();
            when(turtleStatsRepository.findByOrderByTotalPointsDesc(any(Pageable.class)))
                    .thenReturn(List.of(s1, s2));

            // when
            final List<TurtleStats> result = turtleStatsService.findTopByPoints(5);

            // then
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("findOwnedBadgeMap — 사용자 보유 뱃지 ID 맵을 반환한다")
        void findOwnedBadgeMap_returnsBadgeIdMap() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final UserBadge userBadge = UserBadge.builder()
                    .id(UUID.randomUUID())
                    .userId(USER_ID)
                    .badgeId(badgeId)
                    .build();
            when(userBadgeRepository.findByUserIdOrderByAwardedAtDesc(USER_ID))
                    .thenReturn(List.of(userBadge));

            // when
            final var result = turtleStatsService.findOwnedBadgeMap(USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(badgeId)).isEqualTo(userBadge);
        }
    }

    // ─── 17 룰 Happy Path ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: awardEligibleBadges 17 룰 5 축별 경계")
    class AwardEligibleBadgesHappy {

        @Nested
        @DisplayName("참여 신청 축")
        class AppliedAxis {

            @Test
            @DisplayName("applied=1 → FIRST_PARTICIPATION 수여")
            void applied_1_firstParticipation() {
                final UUID badgeId = UUID.randomUUID();
                final Badge b = badge(badgeId, "FIRST_PARTICIPATION");

                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                        .thenReturn(1L);
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(0L);
                when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(List.of());
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                        .thenReturn(0L);
                when(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class)))
                        .thenReturn(List.of("FIRST_PARTICIPATION"));
                when(badgeRepository.findByCodeIn(List.of("FIRST_PARTICIPATION"))).thenReturn(List.of(b));
                when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                        .thenReturn(List.of());
                when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
                when(userBadgeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
                setupClock();

                final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 0, RAID_ID);

                assertThat(awarded).hasSize(1);
                assertThat(awarded.get(0).getCode()).isEqualTo("FIRST_PARTICIPATION");
                verify(eventPublisher).publish(any(BadgeAwardedEvent.class));
            }
        }

        @Nested
        @DisplayName("QR 인증 횟수 축")
        class VerifiedAxis {

            @Test
            @DisplayName("verified=1 → FIRST_VERIFICATION 수여")
            void verified_1_firstVerification() {
                assertSingleBadgeAwarded("FIRST_VERIFICATION", 1L, 0, 0L, 0);
            }

            @Test
            @DisplayName("verified=10 → STEADY_HANDS 수여")
            void verified_10_steadyHands() {
                assertSingleBadgeAwarded("STEADY_HANDS", 10L, 0, 0L, 0);
            }

            @Test
            @DisplayName("verified=30 → FIELD_MASTER 수여")
            void verified_30_fieldMaster() {
                assertSingleBadgeAwarded("FIELD_MASTER", 30L, 0, 0L, 0);
            }

            @Test
            @DisplayName("verified=50 → CLEANUP_EXPERT 수여")
            void verified_50_cleanupExpert() {
                assertSingleBadgeAwarded("CLEANUP_EXPERT", 50L, 0, 0L, 0);
            }

            private void assertSingleBadgeAwarded(
                    final String code,
                    final long verifiedCount,
                    final int streak,
                    final long hostCount,
                    final int totalPoints) {
                final UUID badgeId = UUID.randomUUID();
                final Badge b = badge(badgeId, code);

                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                        .thenReturn(0L);
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(verifiedCount);
                when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(List.of());
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                        .thenReturn(hostCount);
                when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of(code));
                when(badgeRepository.findByCodeIn(List.of(code))).thenReturn(List.of(b));
                when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                        .thenReturn(List.of());
                when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
                when(userBadgeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
                setupClock();

                final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, totalPoints, RAID_ID);

                assertThat(awarded).hasSize(1);
                assertThat(awarded.get(0).getCode()).isEqualTo(code);
            }
        }

        @Nested
        @DisplayName("연속 인증 일수 축 — calculateMaxVerifiedStreakDays 위임 검증")
        class StreakAxis {

            @Test
            @DisplayName("3일 연속 PARTICIPATION_VERIFIED 로그 → snapshot.maxVerifiedStreakDays=3 전달")
            void streak_3days_passedToSnapshot() {
                // given — 3 일 연속 로그 mock
                final OffsetDateTime day1 = OffsetDateTime.now(ZoneId.of("Asia/Seoul")).minusDays(2);
                final OffsetDateTime day2 = OffsetDateTime.now(ZoneId.of("Asia/Seoul")).minusDays(1);
                final OffsetDateTime day3 = OffsetDateTime.now(ZoneId.of("Asia/Seoul"));

                final ActivityLog log1 = buildActivityLog(day3);
                final ActivityLog log2 = buildActivityLog(day2);
                final ActivityLog log3 = buildActivityLog(day1);

                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                        .thenReturn(0L);
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(3L);
                when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(
                        USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(List.of(log1, log2, log3));
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                        .thenReturn(0L);
                when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of());

                // when
                turtleStatsService.awardEligibleBadges(USER_ID, 0, null);

                // then — snapshot 의 maxVerifiedStreakDays=3 로 badgePolicy 에 전달되었는지 검증
                final org.mockito.ArgumentCaptor<BadgeProgressSnapshot> captor =
                        org.mockito.ArgumentCaptor.forClass(BadgeProgressSnapshot.class);
                verify(badgePolicy).evaluateBadgesToAward(captor.capture());
                assertThat(captor.getValue().maxVerifiedStreakDays()).isEqualTo(3);
            }

            private ActivityLog buildActivityLog(final OffsetDateTime occurredAt) {
                return ActivityLog.builder()
                        .id(UUID.randomUUID())
                        .userId(USER_ID)
                        .activityType(ActivityType.PARTICIPATION_VERIFIED)
                        .occurredAt(occurredAt)
                        .earnedPoints(0)
                        .build();
            }
        }

        @Nested
        @DisplayName("포인트 축")
        class PointAxis {

            @Test
            @DisplayName("totalPoints=100 → GROWTH_START 수여")
            void points_100_growthStart() {
                assertSingleBadgeAwardedByPoints("GROWTH_START", 100);
            }

            @Test
            @DisplayName("totalPoints=1500 → SEA_PROTECTOR 수여")
            void points_1500_seaProtector() {
                assertSingleBadgeAwardedByPoints("SEA_PROTECTOR", 1500);
            }

            @Test
            @DisplayName("totalPoints=3000 → LEGENDARY_TURTLE 수여")
            void points_3000_legendaryTurtle() {
                assertSingleBadgeAwardedByPoints("LEGENDARY_TURTLE", 3000);
            }

            private void assertSingleBadgeAwardedByPoints(final String code, final int totalPoints) {
                final UUID badgeId = UUID.randomUUID();
                final Badge b = badge(badgeId, code);

                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                        .thenReturn(0L);
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(0L);
                when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(List.of());
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                        .thenReturn(0L);
                when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of(code));
                when(badgeRepository.findByCodeIn(List.of(code))).thenReturn(List.of(b));
                when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                        .thenReturn(List.of());
                when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
                when(userBadgeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
                setupClock();

                final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, totalPoints, RAID_ID);

                assertThat(awarded).hasSize(1);
                assertThat(awarded.get(0).getCode()).isEqualTo(code);
            }
        }

        @Nested
        @DisplayName("주최 보너스 축")
        class HostAxis {

            @Test
            @DisplayName("hostBonus=1 → FIRST_HOST 수여")
            void host_1_firstHost() {
                assertSingleBadgeAwardedByHost("FIRST_HOST", 1L);
            }

            @Test
            @DisplayName("hostBonus=3 → MEETUP_LEADER 수여")
            void host_3_meetupLeader() {
                assertSingleBadgeAwardedByHost("MEETUP_LEADER", 3L);
            }

            @Test
            @DisplayName("hostBonus=10 → COMMUNITY_MAKER 수여")
            void host_10_communityMaker() {
                assertSingleBadgeAwardedByHost("COMMUNITY_MAKER", 10L);
            }

            private void assertSingleBadgeAwardedByHost(final String code, final long hostCount) {
                final UUID badgeId = UUID.randomUUID();
                final Badge b = badge(badgeId, code);

                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                        .thenReturn(0L);
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(0L);
                when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                        .thenReturn(List.of());
                when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                        .thenReturn(hostCount);
                when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of(code));
                when(badgeRepository.findByCodeIn(List.of(code))).thenReturn(List.of(b));
                when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                        .thenReturn(List.of());
                when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
                when(userBadgeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
                setupClock();

                final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 0, RAID_ID);

                assertThat(awarded).hasSize(1);
                assertThat(awarded.get(0).getCode()).isEqualTo(code);
            }
        }
    }

    // ─── 중복 방지 ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("중복 방지: 사전 조회 + UNIQUE race")
    class DuplicatePrevention {

        /**
         * ActivityLogService.record 의 dedupKey=null 이라 ActivityLog 자체는 중복 허용.
         * 뱃지 중복 방지는 user_badges UNIQUE + 사전 조회 책임.
         */
        @Test
        @DisplayName("사전 조회 — userBadgeRepository 가 이미 보유 ID 반환 시 수여 제외, 이벤트 미발행")
        void alreadyOwned_excludedByPreQuery() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final Badge b = badge(badgeId, "FIRST_PARTICIPATION");
            final UserBadge owned = UserBadge.builder()
                    .id(UUID.randomUUID())
                    .userId(USER_ID)
                    .badgeId(badgeId)
                    .build();

            setupCountMocks(0L, 0L, 0L);
            when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of("FIRST_PARTICIPATION"));
            when(badgeRepository.findByCodeIn(any())).thenReturn(List.of(b));
            when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                    .thenReturn(List.of(owned));

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 0, null);

            // then
            assertThat(awarded).isEmpty();
            verify(userBadgeRepository, never()).saveAndFlush(any());
            verify(eventPublisher, never()).publish(any(BadgeAwardedEvent.class));
        }

        @Test
        @DisplayName("UNIQUE race — saveAndFlush 가 DataIntegrityViolationException throw 시 silent skip")
        void uniqueRace_silentSkip() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final Badge b = badge(badgeId, "GROWTH_START");

            setupCountMocks(0L, 0L, 0L);
            when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of("GROWTH_START"));
            when(badgeRepository.findByCodeIn(any())).thenReturn(List.of(b));
            when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                    .thenReturn(List.of());
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(userBadgeRepository.saveAndFlush(any()))
                    .thenThrow(new DataIntegrityViolationException("UNIQUE violation"));
            setupClock(); // awardedAt = OffsetDateTime.now(systemClock) 호출 전 필요

            // when — 예외 전파 없이 정상 반환
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 100, null);

            // then — race skip 됐으므로 awarded 는 비어있음
            assertThat(awarded).isEmpty();
            verify(eventPublisher, never()).publish(any(BadgeAwardedEvent.class));
        }

        private void setupCountMocks(final long verifiedCount, final long appliedCount, final long hostCount) {
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                    .thenReturn(appliedCount);
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(verifiedCount);
            when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(
                    USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(List.of());
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                    .thenReturn(hostCount);
        }
    }

    // ─── BADGE_AWARDED ActivityLog 적재 검증 ─────────────────────────────────

    @Nested
    @DisplayName("BADGE_AWARDED ActivityLog 적재")
    class BadgeAwardedActivityLog {

        @Test
        @DisplayName("수여 성공 시 ActivityLogService.record 가 BADGE_AWARDED + refId=badgeId + earnedPoints=0 으로 호출된다")
        void awarded_recordsBadgeAwardedActivityLog() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final Badge b = badge(badgeId, "FIRST_HOST");

            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                    .thenReturn(0L);
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(0L);
            when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(List.of());
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                    .thenReturn(1L);
            when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of("FIRST_HOST"));
            when(badgeRepository.findByCodeIn(any())).thenReturn(List.of(b));
            when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                    .thenReturn(List.of());
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(userBadgeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
            setupClock();

            // when
            turtleStatsService.awardEligibleBadges(USER_ID, 0, RAID_ID);

            // then
            verify(activityLogService).record(
                    eq(USER_ID),
                    eq(ActivityType.BADGE_AWARDED),
                    eq(badgeId),
                    eq("뱃지 수여: FIRST_HOST"),
                    eq(null),
                    eq(0),
                    any(OffsetDateTime.class));
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("findTopByPoints — limit=0 이면 내부적으로 max(1,0)=1 로 보정하여 쿼리한다")
        void findTopByPoints_limit0_clampsToOne() {
            // given
            when(turtleStatsRepository.findByOrderByTotalPointsDesc(any(Pageable.class)))
                    .thenReturn(List.of());

            // when
            turtleStatsService.findTopByPoints(0);

            // then — PageRequest.of(0, Math.max(1,0)) = PageRequest.of(0, 1) 로 호출됨을 검증
            verify(turtleStatsRepository).findByOrderByTotalPointsDesc(
                    org.springframework.data.domain.PageRequest.of(0, 1));
        }

        @Test
        @DisplayName("addPoints — points=0 이면 totalPoints 변화 없이 pickup 만 증가한다")
        void addPoints_zeroPoints_onlyIncreasesPickup() {
            // given
            final TurtleStats stats = freshStats();
            when(turtleStatsRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(stats));

            // when
            final TurtleStats result = turtleStatsService.addPoints(USER_ID, 0);

            // then
            assertThat(result.getTotalPoints()).isEqualTo(0);
            assertThat(result.getTotalPickups()).isEqualTo(1);
        }

        @Test
        @DisplayName("awardEligibleBadges — eligibleCodes 비어있으면 DB 조회 없이 빈 목록 반환")
        void awardEligibleBadges_emptyEligibleCodes_returnsEmptyWithoutDbQuery() {
            // given
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_APPLIED))
                    .thenReturn(0L);
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(0L);
            when(activityLogRepository.findByUserIdAndActivityTypeOrderByOccurredAtDesc(USER_ID, ActivityType.PARTICIPATION_VERIFIED))
                    .thenReturn(List.of());
            when(activityLogRepository.countByUserIdAndActivityType(USER_ID, ActivityType.HOST_BONUS_AWARDED))
                    .thenReturn(0L);
            when(badgePolicy.evaluateBadgesToAward(any())).thenReturn(List.of());

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 0, null);

            // then
            assertThat(awarded).isEmpty();
            verify(badgeRepository, never()).findByCodeIn(any());
            verify(userBadgeRepository, never()).findByUserIdAndBadgeIdIn(any(), any());
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("addPoints — userId가 null이면 NullPointerException을 던진다")
        void addPoints_nullUserId_throwsNpe() {
            assertThatThrownBy(() -> turtleStatsService.addPoints(null, 100))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("awardEligibleBadges — userId가 null이면 NullPointerException을 던진다")
        void awardEligibleBadges_nullUserId_throwsNpe() {
            assertThatThrownBy(() -> turtleStatsService.awardEligibleBadges(null, 100, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─── 시민 클린업 주최자 보너스 정산 ─────────────────────────────────────────────

    @Nested
    @DisplayName("awardCitizenHostBonus — 종료 시점 호스트 보너스 정산")
    class AwardCitizenHostBonusTests {

        private Raid citizenRaid(final UUID creatorId) {
            return Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.CITIZEN)
                    .creatorId(creatorId)
                    .title("시민 raid")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now(ZoneOffset.UTC).minusHours(1))
                    .endAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5))
                    .build();
        }

        private Raid officialRaid() {
            return Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.OFFICIAL)
                    .creatorId(UUID.randomUUID())
                    .title("공식 raid")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now(ZoneOffset.UTC).minusHours(1))
                    .endAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5))
                    .build();
        }

        @Test
        @DisplayName("non-CITIZEN raid 면 정책 호출 자체를 skip 한다")
        void officialRaid_skip() {
            final Raid raid = officialRaid();

            turtleStatsService.awardCitizenHostBonus(raid, 30);

            verify(pointPolicy, never()).calculateCitizenHostBonus(anyInt());
            verify(activityLogService, never()).record(
                    any(UUID.class), any(ActivityType.class), any(UUID.class),
                    any(String.class), any(String.class), anyInt(), any(OffsetDateTime.class));
        }

        @Test
        @DisplayName("creatorId 가 null 이면 정책 호출 자체를 skip 한다")
        void nullCreator_skip() {
            final Raid raid = citizenRaid(null);

            turtleStatsService.awardCitizenHostBonus(raid, 30);

            verify(pointPolicy, never()).calculateCitizenHostBonus(anyInt());
            verify(activityLogService, never()).record(
                    any(UUID.class), any(ActivityType.class), any(UUID.class),
                    any(String.class), any(String.class), anyInt(), any(OffsetDateTime.class));
        }

        @Test
        @DisplayName("verifiedCount<10 이라 reward=0 이면 ActivityLog 적재를 skip 한다")
        void rewardZero_skipRecord() {
            final UUID hostId = UUID.randomUUID();
            final Raid raid = citizenRaid(hostId);
            when(pointPolicy.calculateCitizenHostBonus(5)).thenReturn(0);
            // reward=0 path 는 OffsetDateTime.now(systemClock) 호출 자체가 일어나지 않으므로
            // setupClock 은 의도적으로 호출하지 않는다 (UnnecessaryStubbing 회피).

            turtleStatsService.awardCitizenHostBonus(raid, 5);

            verify(activityLogService, never()).record(
                    any(UUID.class), any(ActivityType.class), any(UUID.class),
                    any(String.class), any(String.class), anyInt(), any(OffsetDateTime.class));
            verify(turtleStatsRepository, never()).findByIdForUpdate(any(UUID.class));
        }

        @Test
        @DisplayName("record() 가 false (중복) 면 addPoints 와 뱃지 평가가 실행되지 않는다")
        void recordFalse_skipAddPointsAndBadges() {
            final UUID hostId = UUID.randomUUID();
            final Raid raid = citizenRaid(hostId);
            when(pointPolicy.calculateCitizenHostBonus(10)).thenReturn(30);
            when(activityLogService.record(
                    eq(hostId),
                    eq(ActivityType.HOST_BONUS_AWARDED),
                    eq(RAID_ID),
                    eq("시민 클린업 주최 보너스"),
                    eq("HOST_BONUS:" + RAID_ID),
                    eq(30),
                    any(OffsetDateTime.class)))
                    .thenReturn(false);
            setupClock();

            turtleStatsService.awardCitizenHostBonus(raid, 10);

            // record 는 1회 호출되었지만 false 반환 → 이후 적립/평가 path 가 끊긴다
            verify(turtleStatsRepository, never()).findByIdForUpdate(any(UUID.class));
            verify(badgePolicy, never()).evaluateBadgesToAward(any(BadgeProgressSnapshot.class));
        }

        @Test
        @DisplayName("정상 시 reward 가 적립되고 뱃지 평가 chain 이 trigger 된다")
        void happyPath_addPointsAndAwardBadges() {
            final UUID hostId = UUID.randomUUID();
            final Raid raid = citizenRaid(hostId);
            when(pointPolicy.calculateCitizenHostBonus(10)).thenReturn(30);
            when(activityLogService.record(
                    eq(hostId),
                    eq(ActivityType.HOST_BONUS_AWARDED),
                    eq(RAID_ID),
                    eq("시민 클린업 주최 보너스"),
                    eq("HOST_BONUS:" + RAID_ID),
                    eq(30),
                    any(OffsetDateTime.class)))
                    .thenReturn(true);

            final TurtleStats hostStats = TurtleStats.builder().userId(hostId).build();
            when(turtleStatsRepository.findByIdForUpdate(hostId)).thenReturn(Optional.of(hostStats));
            when(badgePolicy.evaluateBadgesToAward(any(BadgeProgressSnapshot.class))).thenReturn(List.of());
            setupClock();

            turtleStatsService.awardCitizenHostBonus(raid, 10);

            verify(turtleStatsRepository).findByIdForUpdate(hostId);
            assertThat(hostStats.getTotalPoints()).isEqualTo(30);
            verify(badgePolicy).evaluateBadgesToAward(any(BadgeProgressSnapshot.class));
        }
    }
}
