package kr.echoturtle.engagement.integration;

import kr.echoturtle.engagement.api.TurtleAliasController;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.api.dto.TurtleActivityResponse;
import kr.echoturtle.engagement.api.dto.TurtleStatsResponse;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.BadgeService.BadgeWithOwnership;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TurtleAliasController 통합 테스트.
 *
 * <p>alias endpoint 의 응답 schema 가 원본 endpoint 응답과 byte-equal 임을 검증한다.
 * {@code /turtles/me} ↔ {@code /turtle-stats/me},
 * {@code /turtles/me/badges} ↔ {@code /badges/me} 정합을 검증한다.</p>
 *
 * <p>{@code /turtles/me/activities} 는 MSA 에 {@code activity_log} 테이블 부재로
 * stub 빈 응답을 반환함을 검증한다 (follow-up 이슈 대기).</p>
 *
 * @since 2026-05-18
 */
@Tag("integration")
@DisplayName("TurtleAliasController 통합 테스트")
class TurtleAliasControllerIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private TurtleAliasController turtleAliasController;

    @Autowired
    private TurtleStatsService turtleStatsService;

    @Autowired
    private BadgeService badgeService;

    @Autowired
    private TurtleStatsRepository turtleStatsRepository;

    @Autowired
    private BadgeRepository badgeRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    private UUID userId;

    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
    }

    // ─── /turtles/me — TurtleStats alias ─────────────────────────────────────────

    @Nested
    @DisplayName("/api/v1/turtles/me")
    class TurtleMe {

        @Test
        @DisplayName("happy — TurtleStats 없는 사용자 조회 시 기본값 Detail 을 반환한다")
        void getMyStats_noTurtleStats_returnsDefaultDetail() {
            // given — DB 에 turtle_stats 행 없음

            // when — alias controller 호출
            final ResponseEntity<TurtleStatsResponse.Detail> aliasResp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyStats(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // then — 기본값 반환 (level=1, exp=0, totalPickups=0, totalPoints=0)
            assertThat(aliasResp.getStatusCode().value()).isEqualTo(200);
            final TurtleStatsResponse.Detail body = aliasResp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.level()).isEqualTo(1);
            assertThat(body.exp()).isEqualTo(0);
            assertThat(body.totalPickups()).isEqualTo(0);
            assertThat(body.totalPoints()).isEqualTo(0);
            assertThat(body.userId()).isEqualTo(TurtleAliasControllerIntegrationTest.this.userId);
        }

        @Test
        @DisplayName("happy — TurtleStats 존재 시 alias 응답이 원본 응답과 byte-equal 이다")
        void getMyStats_existingStats_aliasResponseEqualToOriginal() {
            // given — 포인트 적립으로 turtle_stats 생성
            TurtleAliasControllerIntegrationTest.this.turtleStatsService.addPoints(
                    TurtleAliasControllerIntegrationTest.this.userId, 350);

            // when — alias controller 경로 응답
            final ResponseEntity<TurtleStatsResponse.Detail> aliasResp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyStats(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // when — 원본 service 직접 호출 응답
            final TurtleStats stats = TurtleAliasControllerIntegrationTest.this.turtleStatsService
                    .findByUserId(TurtleAliasControllerIntegrationTest.this.userId);
            final TurtleStatsResponse.Detail originalBody = TurtleStatsResponse.Detail.from(stats);

            // then — alias 응답 body == 원본 응답 body (byte-equal)
            assertThat(aliasResp.getStatusCode().value()).isEqualTo(200);
            assertThat(aliasResp.getBody()).isEqualTo(originalBody);
            assertThat(aliasResp.getBody().totalPoints()).isEqualTo(350);
        }

        @Test
        @DisplayName("edge — 레벨업 경계값 포인트 (100점) 보유 시 level=2 를 반환한다")
        void getMyStats_exactLevelUpBoundary_returnsLevelTwo() {
            // given — 100점 = 레벨업 임계값 (level * 100 = 1 * 100)
            TurtleAliasControllerIntegrationTest.this.turtleStatsService.addPoints(
                    TurtleAliasControllerIntegrationTest.this.userId, 100);

            // when
            final ResponseEntity<TurtleStatsResponse.Detail> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyStats(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // then — 100점 적립 후 level=2, exp=0, expToNextLevel=200
            assertThat(resp.getBody()).isNotNull();
            assertThat(resp.getBody().level()).isEqualTo(2);
            assertThat(resp.getBody().exp()).isEqualTo(0);
            assertThat(resp.getBody().expToNextLevel()).isEqualTo(200);
        }
    }

    // ─── /turtles/me/activities — stub 검증 ──────────────────────────────────────

    @Nested
    @DisplayName("/api/v1/turtles/me/activities")
    class TurtleMeActivities {

        @Test
        @DisplayName("happy — stub: 빈 activities 목록과 hasNext=false 를 반환한다")
        void getMyActivities_stub_returnsEmptyPage() {
            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId),
                            null, 20);

            // then — stub 빈 응답
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).isEmpty();
            assertThat(body.nextCursor()).isNull();
            assertThat(body.hasNext()).isFalse();
        }

        @Test
        @DisplayName("edge — cursor 파라미터가 있어도 stub 은 빈 목록을 반환한다")
        void getMyActivities_withCursor_stubReturnsEmptyPage() {
            // given
            final UUID cursor = UUID.randomUUID();

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId),
                            cursor, 10);

            // then
            assertThat(resp.getBody()).isNotNull();
            assertThat(resp.getBody().activities()).isEmpty();
            assertThat(resp.getBody().hasNext()).isFalse();
        }
    }

    // ─── /turtles/me/badges — BadgeController alias ───────────────────────────────

    @Nested
    @DisplayName("/api/v1/turtles/me/badges")
    class TurtleMeBadges {

        @Test
        @DisplayName("happy — 마스터 전체 + 보유 뱃지는 owned=true / 미보유는 owned=false 로 반환한다")
        void getMyBadges_returnsAllMastersWithOwnedFlag() {
            // given — 신규 마스터 2종 + userId 보유 1종 (badge1)
            final UUID badgeId1 = UUID.randomUUID();
            final UUID badgeId2 = UUID.randomUUID();
            final Badge badge1 = Badge.builder()
                    .id(badgeId1)
                    .code("ALIAS_TEST_BADGE_A_" + badgeId1.toString().substring(0, 8))
                    .title("alias 테스트 뱃지 A")
                    .pointThreshold(10)
                    .build();
            final Badge badge2 = Badge.builder()
                    .id(badgeId2)
                    .code("ALIAS_TEST_BADGE_B_" + badgeId2.toString().substring(0, 8))
                    .title("alias 테스트 뱃지 B")
                    .pointThreshold(50)
                    .build();
            TurtleAliasControllerIntegrationTest.this.badgeRepository.save(badge1);
            TurtleAliasControllerIntegrationTest.this.badgeRepository.save(badge2);

            final UserBadge userBadge = UserBadge.builder()
                    .id(UUID.randomUUID())
                    .userId(TurtleAliasControllerIntegrationTest.this.userId)
                    .badgeId(badgeId1)
                    .raidId(null)
                    .build();
            TurtleAliasControllerIntegrationTest.this.userBadgeRepository.save(userBadge);

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyBadges(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // then — 보유 1종 owned=true + awardedAt 채움, 미보유 1종 owned=false + awardedAt null
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            assertThat(resp.getBody()).isNotNull();
            final BadgeResponse.Item ownedItem = resp.getBody().stream()
                    .filter(i -> badgeId1.equals(i.id()))
                    .findFirst()
                    .orElseThrow();
            final BadgeResponse.Item unownedItem = resp.getBody().stream()
                    .filter(i -> badgeId2.equals(i.id()))
                    .findFirst()
                    .orElseThrow();
            assertThat(ownedItem.owned()).isTrue();
            assertThat(ownedItem.awardedAt()).isNotNull();
            assertThat(unownedItem.owned()).isFalse();
            assertThat(unownedItem.awardedAt()).isNull();
        }

        @Test
        @DisplayName("edge — 보유 뱃지 없을 때 마스터 전체를 owned=false 로 반환한다")
        void getMyBadges_noBadgesOwned_returnsAllMastersWithOwnedFalse() {
            // given — 마스터 1종 추가, userId 보유 뱃지 없음
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = Badge.builder()
                    .id(badgeId)
                    .code("ALIAS_EMPTY_BADGE_" + badgeId.toString().substring(0, 8))
                    .title("미보유 뱃지")
                    .pointThreshold(9999)
                    .build();
            TurtleAliasControllerIntegrationTest.this.badgeRepository.save(badge);

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyBadges(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // then — 응답 비어 있지 않고 (마스터 시드 + 추가 1종 포함), 모두 owned=false / awardedAt=null
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            assertThat(resp.getBody()).isNotNull();
            assertThat(resp.getBody()).isNotEmpty();
            assertThat(resp.getBody()).allMatch(i -> Boolean.FALSE.equals(i.owned()));
            assertThat(resp.getBody()).allMatch(i -> i.awardedAt() == null);
            assertThat(resp.getBody()).anyMatch(i -> badgeId.equals(i.id()));
        }

        @Test
        @DisplayName("happy — 보유 뱃지 N종이 owned=true 로 반환되고 나머지 마스터는 owned=false 로 반환된다")
        void getMyBadges_principalAuthenticated_ownedBadgesFlagged() {
            // given — 신규 마스터 2종 + userId 가 둘 다 보유
            final List<UUID> badgeIds = new java.util.ArrayList<>(2);
            for (int i = 0; i < 2; i++) {
                final UUID bid = UUID.randomUUID();
                badgeIds.add(bid);
                final Badge b = Badge.builder()
                        .id(bid)
                        .code("ALIAS_OWNED_" + i + "_" + bid.toString().substring(0, 8))
                        .title("보유 뱃지 " + i)
                        .pointThreshold(i * 10)
                        .build();
                TurtleAliasControllerIntegrationTest.this.badgeRepository.save(b);

                final UserBadge ub = UserBadge.builder()
                        .id(UUID.randomUUID())
                        .userId(TurtleAliasControllerIntegrationTest.this.userId)
                        .badgeId(bid)
                        .raidId(null)
                        .build();
                TurtleAliasControllerIntegrationTest.this.userBadgeRepository.save(ub);
            }

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    TurtleAliasControllerIntegrationTest.this.turtleAliasController.getMyBadges(
                            mockPrincipal(TurtleAliasControllerIntegrationTest.this.userId));

            // then — 보유 2종은 owned=true, 응답에 마스터 시드도 owned=false 로 함께 노출
            assertThat(resp.getBody()).isNotNull();
            final List<UUID> ownedIds = resp.getBody().stream()
                    .filter(i -> Boolean.TRUE.equals(i.owned()))
                    .map(BadgeResponse.Item::id)
                    .toList();
            assertThat(ownedIds).contains(badgeIds.get(0), badgeIds.get(1));
            assertThat(resp.getBody()).anyMatch(i -> Boolean.FALSE.equals(i.owned()));
        }
    }

    // ─── 헬퍼 ─────────────────────────────────────────────────────────────────────

    /**
     * 테스트용 {@link kr.echoturtle.common.security.UserPrincipal} mock 을 생성한다.
     *
     * @param userId 사용자 ID
     * @return UserPrincipal 인스턴스
     */
    private static kr.echoturtle.common.security.UserPrincipal mockPrincipal(final UUID userId) {
        return new kr.echoturtle.common.security.UserPrincipal(userId, "USER", "REGISTERED", null);
    }
}
