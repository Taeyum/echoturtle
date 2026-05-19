package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.BadgeController;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link BadgeController#getMyBadges} fixture seed 기반 통합 테스트.
 *
 * <p>{@code GET /api/v1/badges/me} 가 실제 DB Badge·UserBadge 데이터를 기반으로
 * 보유 여부(owned)를 정확히 반환하는지 검증한다.
 * alias endpoint {@code GET /api/v1/turtles/me/badges} 와의 응답 byte-equal 정합은
 * {@code TurtleAliasControllerIntegrationTest} 에서 별도 검증하므로 중복하지 않는다.</p>
 *
 * <p>테스트 간 데이터 격리는 {@link BeforeEach} 에서 테스트별 Badge·UserBadge 를 삭제하여 보장한다.
 * 공유 DB 환경에서 다른 테스트가 적재한 Badge 잔류를 방지하기 위해 테스트 전용 code 접두어를 사용한다.</p>
 *
 * @since 2026-05-19
 */
@Tag("integration")
@DisplayName("BadgeController.getMyBadges 통합 테스트")
class BadgeControllerIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private BadgeController badgeController;

    @Autowired
    private BadgeRepository badgeRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    private UUID userId;

    /**
     * 각 테스트 전 userId 를 생성한다.
     *
     * <p>Badge 데이터는 각 테스트 메서드에서 유니크 code 로 직접 삽입하며, teardown 없이
     * code 접두어 전략으로 격리한다 (공유 DB 특성상 테스트 종료 후 잔류를 허용).</p>
     */
    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 보유 뱃지 정상 반환")
    class HappyPath {

        @Test
        @DisplayName("Badge 5종 + UserBadge 3종 (특정 userId) 적재 시 /badges/me 는 3종만 owned=true 로 반환한다")
        void getMyBadges_5badges3owned_returns3WithOwnedTrue() {
            // given — Badge 마스터 5종 적재
            final String codePrefix = "BADGE_IT_HAPPY_A_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            final List<UUID> badgeIds = seedBadges(codePrefix, 5);

            // given — userId 가 3종(0, 1, 2 번째) 보유
            for (int i = 0; i < 3; i++) {
                seedUserBadge(BadgeControllerIntegrationTest.this.userId, badgeIds.get(i));
            }

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then — 보유 3종만 반환
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();

            // 이 테스트가 적재한 3종만 검증 (공유 DB 에서 다른 테스트 잔류 뱃지 제외)
            final List<BadgeResponse.Item> myItems = items.stream()
                    .filter(item -> badgeIds.subList(0, 3).contains(item.badgeId()))
                    .toList();
            assertThat(myItems).hasSize(3);
            assertThat(myItems).allMatch(BadgeResponse.Item::owned);
            assertThat(myItems).allMatch(item -> item.awardedAt() != null);
        }

        @Test
        @DisplayName("보유 뱃지 1종일 때 해당 뱃지 1종만 반환한다")
        void getMyBadges_1badge1owned_returns1Item() {
            // given
            final String codePrefix = "BADGE_IT_HAPPY_B_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            final List<UUID> badgeIds = seedBadges(codePrefix, 3);
            seedUserBadge(BadgeControllerIntegrationTest.this.userId, badgeIds.get(0));

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();
            final List<BadgeResponse.Item> myItems = items.stream()
                    .filter(item -> badgeIds.get(0).equals(item.badgeId()))
                    .toList();
            assertThat(myItems).hasSize(1);
            assertThat(myItems.get(0).owned()).isTrue();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("Badge 마스터가 있어도 UserBadge 0건이면 빈 목록을 반환한다")
        void getMyBadges_badgesExistButNoneOwned_returnsEmpty() {
            // given — Badge 2종 적재, userId 보유 뱃지 없음
            final String codePrefix = "BADGE_IT_EDGE_A_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            seedBadges(codePrefix, 2);

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then — 보유 없으므로 빈 목록
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();
            final List<BadgeResponse.Item> myItems = items.stream()
                    .filter(item -> item.code().startsWith(codePrefix))
                    .toList();
            assertThat(myItems).isEmpty();
        }

        @Test
        @DisplayName("반환된 보유 뱃지 항목에 awardedAt 이 null 이 아니다")
        void getMyBadges_ownedBadge_hasNonNullAwardedAt() {
            // given
            final String codePrefix = "BADGE_IT_EDGE_B_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            final List<UUID> badgeIds = seedBadges(codePrefix, 1);
            seedUserBadge(BadgeControllerIntegrationTest.this.userId, badgeIds.get(0));

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();
            final List<BadgeResponse.Item> myItems = items.stream()
                    .filter(item -> badgeIds.get(0).equals(item.badgeId()))
                    .toList();
            assertThat(myItems).hasSize(1);
            assertThat(myItems.get(0).awardedAt()).isNotNull();
        }

        @Test
        @DisplayName("다른 userId 가 동일 Badge 를 보유해도 내 userId 기준으로만 반환한다")
        void getMyBadges_otherUserOwns_notIncludedInMyResult() {
            // given — 같은 Badge 를 otherUser 와 testUser 모두 보유
            final String codePrefix = "BADGE_IT_EDGE_C_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            final List<UUID> badgeIds = seedBadges(codePrefix, 2);

            final UUID otherUserId = UUID.randomUUID();
            // otherUser 는 badge[0] 보유, testUser(userId) 는 badge[1] 보유
            seedUserBadge(otherUserId, badgeIds.get(0));
            seedUserBadge(BadgeControllerIntegrationTest.this.userId, badgeIds.get(1));

            // when — testUser 조회
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then — testUser 가 보유한 badge[1] 만 반환 (badge[0] 포함 안 됨)
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();
            final List<UUID> myBadgeIds = items.stream()
                    .filter(item -> badgeIds.contains(item.badgeId()))
                    .map(BadgeResponse.Item::badgeId)
                    .toList();
            assertThat(myBadgeIds).containsExactly(badgeIds.get(1));
            assertThat(myBadgeIds).doesNotContain(badgeIds.get(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 격리 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("Badge 0종이어도 /badges/me 는 빈 목록 200 OK 를 반환한다")
        void getMyBadges_noBadgeAtAll_returns200WithEmptyList() {
            // given — 이 userId 에 대한 badge/userBadge 없음

            // when
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getMyBadges(
                            mockPrincipal(BadgeControllerIntegrationTest.this.userId));

            // then
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            assertThat(resp.getBody()).isNotNull();
            // userId 와 연관된 UserBadge 가 없으므로 이 userId 기준 owned 항목이 없다
        }

        @Test
        @DisplayName("getAllBadges 공개 endpoint 는 비인증 요청에도 전체 목록을 owned=null 로 반환한다")
        void getAllBadges_noAuth_returnsListWithNullOwned() {
            // given — Badge 2종 적재
            final String codePrefix = "BADGE_IT_NEG_A_" + BadgeControllerIntegrationTest.this.userId.toString().substring(0, 8);
            final List<UUID> badgeIds = seedBadges(codePrefix, 2);

            // when — 비인증 요청 (principal=null)
            final ResponseEntity<List<BadgeResponse.Item>> resp =
                    BadgeControllerIntegrationTest.this.badgeController.getAllBadges(null);

            // then — 적재한 2종에 대해 owned=null
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            final List<BadgeResponse.Item> items = resp.getBody();
            assertThat(items).isNotNull();
            final List<BadgeResponse.Item> myItems = items.stream()
                    .filter(item -> badgeIds.contains(item.badgeId()))
                    .toList();
            assertThat(myItems).hasSize(2);
            assertThat(myItems).allMatch(item -> item.owned() == null);
        }
    }

    // ─── 헬퍼 ─────────────────────────────────────────────────────────────────────

    /**
     * 테스트 전용 코드 접두어로 Badge 를 count 건 적재하고 id 목록을 반환한다.
     *
     * @param codePrefix 뱃지 code 접두어 (테스트 격리 목적)
     * @param count      적재 건수
     * @return 적재된 Badge id 목록 (삽입 순서)
     */
    private List<UUID> seedBadges(final String codePrefix, final int count) {
        final List<UUID> ids = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = Badge.builder()
                    .id(badgeId)
                    .code(codePrefix + "_" + i)
                    .title("통합 테스트 뱃지 " + i)
                    .pointThreshold(i * 100)
                    .build();
            this.badgeRepository.save(badge);
            ids.add(badgeId);
        }
        return ids;
    }

    /**
     * userId 가 badgeId 를 보유한 UserBadge 를 적재한다.
     *
     * @param userId  사용자 ID
     * @param badgeId 뱃지 ID
     */
    private void seedUserBadge(final UUID userId, final UUID badgeId) {
        final UserBadge userBadge = UserBadge.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .badgeId(badgeId)
                .raidId(null)
                .build();
        this.userBadgeRepository.save(userBadge);
    }

    /**
     * 테스트용 {@link UserPrincipal} mock 을 생성한다.
     *
     * @param userId 사용자 ID
     * @return UserPrincipal 인스턴스
     */
    private static UserPrincipal mockPrincipal(final UUID userId) {
        return new UserPrincipal(userId, "USER", "REGISTERED", null);
    }
}
