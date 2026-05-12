package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.engagement.application.event.BadgeAwardedEvent;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.domain.UserBadge;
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
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TurtleStatsService 단위 테스트.
 *
 * <p>포인트 적립, 랭킹 조회, 뱃지 수여 흐름 및 예외 경로를 검증한다.</p>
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

    @InjectMocks
    TurtleStatsService turtleStatsService;

    private static final UUID USER_ID = UUID.randomUUID();

    /** 초기 상태의 TurtleStats 픽스처를 반환한다. */
    private static TurtleStats freshStats() {
        return TurtleStats.builder().userId(USER_ID).build();
    }

    /** 지정 ID와 임계값으로 뱃지 픽스처를 반환한다. */
    private static Badge badge(final UUID id, final int threshold) {
        return Badge.builder()
                .id(id)
                .code("BADGE_" + threshold)
                .title("뱃지 " + threshold)
                .pointThreshold(threshold)
                .build();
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

        @Test
        @DisplayName("awardEligibleBadges — 임계값 달성한 미보유 뱃지를 신규 수여하고 BadgeAwardedEvent 를 Outbox 에 저장한다")
        void awardEligibleBadges_eligible_awardsAndPublishesEvent() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = badge(badgeId, 100);
            final UUID newBadgeRecordId = UUID.randomUUID();

            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of(badge));
            when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                    .thenReturn(List.of());
            when(uuidV7Generator.next()).thenReturn(newBadgeRecordId);
            when(userBadgeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 150, null);

            // then
            assertThat(awarded).hasSize(1);
            assertThat(awarded.get(0).getId()).isEqualTo(badgeId);
            verify(userBadgeRepository).save(any(UserBadge.class));
            verify(eventPublisher).publish(any(BadgeAwardedEvent.class));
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
        @DisplayName("awardEligibleBadges — 이미 보유한 뱃지는 수여 대상에서 제외하고 이벤트를 발행하지 않는다")
        void awardEligibleBadges_alreadyOwned_excludesAndNoEvent() {
            // given
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = badge(badgeId, 100);
            final UserBadge owned = UserBadge.builder()
                    .id(UUID.randomUUID())
                    .userId(USER_ID)
                    .badgeId(badgeId)
                    .raidId(null)
                    .build();

            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of(badge));
            when(userBadgeRepository.findByUserIdAndBadgeIdIn(eq(USER_ID), any()))
                    .thenReturn(List.of(owned));

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 200, null);

            // then
            assertThat(awarded).isEmpty();
            verify(userBadgeRepository, never()).save(any());
            verify(eventPublisher, never()).publish(any(BadgeAwardedEvent.class));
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
        @DisplayName("awardEligibleBadges — 임계값 미달 시 빈 목록을 반환한다")
        void awardEligibleBadges_belowThreshold_returnsEmpty() {
            // given
            final Badge badge = badge(UUID.randomUUID(), 500);
            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of(badge));

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(USER_ID, 100, null);

            // then
            assertThat(awarded).isEmpty();
            verify(userBadgeRepository, never()).findByUserIdAndBadgeIdIn(any(), any());
        }
    }

}
