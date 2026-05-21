package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.TurtleAliasController;
import kr.echoturtle.engagement.api.dto.TurtleActivityResponse;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TurtleAliasController#getMyActivities} fixture seed 기반 통합 테스트.
 *
 * <p>실제 {@code activity_log} 데이터를 적재한 상태에서 UUIDv7 cursor 페이지네이션의
 * 정확성을 검증한다. 기존 {@code TurtleAliasControllerIntegrationTest} 의 stub 케이스와
 * 달리 실 DB 조회 흐름 전체를 커버한다.</p>
 *
 * <p>테스트 간 데이터 격리는 {@link BeforeEach} 에서 특정 {@code userId} 의 로그를 삭제하여
 * 보장하며, 다른 테스트가 적재한 다른 userId 의 로그는 격리 검증(Negative) 에 활용한다.</p>
 *
 * @since 2026-05-19
 */
@Tag("integration")
@DisplayName("TurtleAliasController.getMyActivities 통합 테스트")
class TurtleAliasControllerActivitiesIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private TurtleAliasController turtleAliasController;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    private UUID userId;

    /**
     * 각 테스트 전 userId 를 생성하고 해당 userId 의 기존 로그를 모두 삭제한다.
     */
    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
        // 공유 DB 환경에서 이전 테스트 잔류 데이터 제거
        final List<ActivityLog> existing =
                this.activityLogRepository.findByUserIdOrderByIdDesc(
                        this.userId, org.springframework.data.domain.Limit.of(1000));
        if (!existing.isEmpty()) {
            this.activityLogRepository.deleteAll(existing);
        }
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 cursor pagination")
    class HappyPath {

        @Test
        @DisplayName("10건 적재 후 limit=5 요청 시 5건 + hasNext=true + nextCursor 가 5번째 로그 id 와 일치한다")
        void getMyActivities_10logs_limit5_returns5WithHasNextAndCursor() {
            // given — 10건 적재
            final List<ActivityLog> logs = seedLogs(TurtleAliasControllerActivitiesIntegrationTest.this.userId, 10);

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 5);

            // then
            assertThat(resp.getStatusCode().value()).isEqualTo(200);
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).hasSize(5);
            assertThat(body.hasNext()).isTrue();
            assertThat(body.nextCursor()).isNotNull();

            // nextCursor 는 반환된 5번째(마지막) 항목의 logId 와 일치해야 한다
            final UUID expectedCursor = body.activities().get(4).logId();
            assertThat(body.nextCursor()).isEqualTo(expectedCursor);
        }

        @Test
        @DisplayName("3건 적재 후 limit=10 요청 시 3건 + hasNext=false + nextCursor=null 이다")
        void getMyActivities_3logs_limit10_returnsAllWithNoNext() {
            // given
            seedLogs(TurtleAliasControllerActivitiesIntegrationTest.this.userId, 3);

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 10);

            // then
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).hasSize(3);
            assertThat(body.hasNext()).isFalse();
            assertThat(body.nextCursor()).isNull();
        }

        @Test
        @DisplayName("cursor 로 페이지 2 조회 시 건너뛴 5건이 정확하게 반환된다 (UUIDv7 DESC 정렬)")
        void getMyActivities_page2WithCursor_returnsCorrectSkippedItems() {
            // given — 10건 적재
            final List<ActivityLog> logs = seedLogs(
                    TurtleAliasControllerActivitiesIntegrationTest.this.userId, 10);

            // when — 페이지 1 조회 (cursor=null, limit=5)
            final ResponseEntity<TurtleActivityResponse.Page> page1Resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 5);
            final TurtleActivityResponse.Page page1 = page1Resp.getBody();
            assertThat(page1).isNotNull();
            final UUID cursorForPage2 = page1.nextCursor();
            assertThat(cursorForPage2).isNotNull();

            // when — 페이지 2 조회 (cursor=페이지1의 nextCursor)
            final ResponseEntity<TurtleActivityResponse.Page> page2Resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            cursorForPage2, 5);
            final TurtleActivityResponse.Page page2 = page2Resp.getBody();

            // then — 페이지 1 + 페이지 2 의 logId 집합이 서로 겹치지 않는다
            assertThat(page2).isNotNull();
            assertThat(page2.activities()).hasSize(5);

            final List<UUID> page1Ids = page1.activities().stream()
                    .map(TurtleActivityResponse.Item::logId).toList();
            final List<UUID> page2Ids = page2.activities().stream()
                    .map(TurtleActivityResponse.Item::logId).toList();
            assertThat(page1Ids).doesNotContainAnyElementsOf(page2Ids);

            // then — 페이지 1 + 페이지 2 를 합하면 전체 10건 id 와 일치한다
            final List<UUID> allLogIds = logs.stream().map(ActivityLog::getId).toList();
            final List<UUID> combinedIds = new ArrayList<>(page1Ids);
            combinedIds.addAll(page2Ids);
            assertThat(combinedIds).containsExactlyInAnyOrderElementsOf(allLogIds);
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("적재 건수가 limit 과 정확히 같을 때 hasNext=false 이다")
        void getMyActivities_logsEqualToLimit_hasNextFalse() {
            // given — 5건 적재 + limit=5 요청
            seedLogs(TurtleAliasControllerActivitiesIntegrationTest.this.userId, 5);

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 5);

            // then — 정확히 limit 건수면 hasNext=false (limit+1 fetch 전략)
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).hasSize(5);
            assertThat(body.hasNext()).isFalse();
            assertThat(body.nextCursor()).isNull();
        }

        @Test
        @DisplayName("활동 0건일 때 빈 activities + hasNext=false + nextCursor=null 을 반환한다")
        void getMyActivities_noLogs_returnsEmptyPage() {
            // given — 로그 없음 (BeforeEach 에서 삭제 완료)

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 20);

            // then
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).isEmpty();
            assertThat(body.hasNext()).isFalse();
            assertThat(body.nextCursor()).isNull();
        }

        @Test
        @DisplayName("ID DESC 정렬로 반환된 활동은 가장 최근 활동이 첫 번째이다")
        void getMyActivities_multiLogs_latestFirst() throws InterruptedException {
            // given — 순차 적재 (UUIDv7 는 시간 순 증가하므로 나중에 적재한 것이 더 큰 UUID)
            final ActivityLog first = buildLog(TurtleAliasControllerActivitiesIntegrationTest.this.userId);
            TurtleAliasControllerActivitiesIntegrationTest.this.activityLogRepository.save(first);
            // UUIDv7 시간 정밀도 보장을 위해 미세 대기
            Thread.sleep(5);
            final ActivityLog second = buildLog(TurtleAliasControllerActivitiesIntegrationTest.this.userId);
            TurtleAliasControllerActivitiesIntegrationTest.this.activityLogRepository.save(second);

            // when
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 10);

            // then — 나중에 적재된 second 가 첫 번째로 반환 (ID DESC)
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).hasSize(2);
            assertThat(body.activities().get(0).logId()).isEqualTo(second.getId());
            assertThat(body.activities().get(1).logId()).isEqualTo(first.getId());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 격리·오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("다른 userId 의 활동 로그만 있을 때 내 활동 조회는 빈 목록을 반환한다")
        void getMyActivities_onlyOtherUserLogs_returnsEmpty() {
            // given — 다른 userId 의 로그 5건 적재
            final UUID otherUserId = UUID.randomUUID();
            seedLogs(otherUserId, 5);

            // when — 나의 userId 로 조회
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 10);

            // then — 다른 사용자의 로그가 노출되지 않는다
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).isEmpty();
            assertThat(body.hasNext()).isFalse();
        }

        @Test
        @DisplayName("cursor 이후 데이터가 없을 때 빈 목록 + hasNext=false 를 반환한다")
        void getMyActivities_cursorExhausted_returnsEmptyWithNoNext() {
            // given — 5건 적재 후 마지막 페이지 cursor 추출
            seedLogs(TurtleAliasControllerActivitiesIntegrationTest.this.userId, 5);
            final ResponseEntity<TurtleActivityResponse.Page> firstResp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            null, 5);
            // 5건 = limit 5, hasNext=false → nextCursor=null 이어야 하나,
            // 마지막 항목 id 를 cursor 로 직접 전달하여 후속 조회 시 빈 응답 검증
            final TurtleActivityResponse.Page firstPage = firstResp.getBody();
            assertThat(firstPage).isNotNull();
            final UUID lastLogId = firstPage.activities().get(firstPage.activities().size() - 1).logId();

            // when — 마지막 항목의 id 를 cursor 로 전달 → 그 이하 데이터 없음
            final ResponseEntity<TurtleActivityResponse.Page> resp =
                    TurtleAliasControllerActivitiesIntegrationTest.this.turtleAliasController.getMyActivities(
                            mockPrincipal(TurtleAliasControllerActivitiesIntegrationTest.this.userId),
                            lastLogId, 10);

            // then
            final TurtleActivityResponse.Page body = resp.getBody();
            assertThat(body).isNotNull();
            assertThat(body.activities()).isEmpty();
            assertThat(body.hasNext()).isFalse();
            assertThat(body.nextCursor()).isNull();
        }
    }

    // ─── 헬퍼 ─────────────────────────────────────────────────────────────────────

    /**
     * 지정 userId 의 활동 로그를 count 건 적재하고 적재된 목록을 반환한다.
     *
     * <p>UUIDv7 시간 순 보장을 위해 각 로그 사이에 1ms 지연을 삽입한다.</p>
     *
     * @param userId 사용자 ID
     * @param count  적재 건수
     * @return 적재된 활동 로그 목록
     */
    private List<ActivityLog> seedLogs(final UUID userId, final int count) {
        final List<ActivityLog> saved = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                try {
                    Thread.sleep(2);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            final ActivityLog log = buildLog(userId);
            saved.add(this.activityLogRepository.save(log));
        }
        return saved;
    }

    /**
     * 단건 활동 로그를 생성한다.
     *
     * @param userId 사용자 ID
     * @return 저장되지 않은 ActivityLog 인스턴스
     */
    private ActivityLog buildLog(final UUID userId) {
        return ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .activityType(ActivityType.PARTICIPATION_APPLIED)
                .earnedPoints(10)
                .description("통합 테스트 활동")
                .occurredAt(OffsetDateTime.now())
                .build();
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
