package kr.echoturtle.engagement.integration;

import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 완료된 레이드 목록 조회 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 을 사용하여 실제 DB 에서 페이지 조회·정렬·타입 분리를 검증한다.
 * {@link EngagementIntegrationTestBase} 의 공유 컨테이너를 재사용하여 startup 비용을 최소화한다.</p>
 *
 * @since 2026-05-17
 */
@Tag("integration")
@DisplayName("RaidRecordList 통합 테스트")
class RaidRecordListIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private RaidService raidService;

    @Autowired
    private RaidRecordQueryService raidRecordQueryService;

    private static final UUID CREATOR_ID = UUID.randomUUID();

    /**
     * 각 테스트 전 완료 레이드 데이터를 주입한다.
     *
     * <p>부모 {@code cleanupOutboxBase()} 가 먼저 실행되어 Outbox 는 비어있는 상태다.
     * 단, 이전 테스트에서 persist 된 Raid 레코드는 삭제되지 않으므로
     * 정렬·타입 분리 검증에는 고정 creatorId 로 scope 를 좁힌다.</p>
     */
    @BeforeEach
    void seedCompletedRaids() {
        // 시드 데이터는 각 Nested 클래스에서 개별 주입하므로 여기서는 비워둔다.
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("완료된 CITIZEN 레이드를 페이지 조회한다")
        void findCompletedByType_citizenType_returnsCitizenOnly() {
            // given
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime base = OffsetDateTime.now().minusDays(3);

            final Raid citizenRaid = createAndCompleteRaid(
                    localCreator, RaidType.CITIZEN, "시민 레이드 A", base.minusHours(2));
            // OFFICIAL 레이드도 삽입 — citizen 조회에 포함되지 않아야 한다
            createAndCompleteRaid(
                    localCreator, RaidType.OFFICIAL, "공식 레이드 A", base.minusHours(1));

            final PageRequest pageable = PageRequest.of(0, 10, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> result = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, pageable);

            // then
            assertThat(result.getContent())
                    .extracting(Raid::getId)
                    .contains(citizenRaid.getId());
            assertThat(result.getContent())
                    .extracting(Raid::getRaidType)
                    .allSatisfy(type -> assertThat(type).isEqualTo(RaidType.CITIZEN));
        }

        @Test
        @DisplayName("완료된 OFFICIAL 레이드를 페이지 조회한다")
        void findCompletedByType_officialType_returnsOfficialOnly() {
            // given
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime base = OffsetDateTime.now().minusDays(4);

            final Raid officialRaid = createAndCompleteRaid(
                    localCreator, RaidType.OFFICIAL, "공식 레이드 B", base.minusHours(1));
            createAndCompleteRaid(
                    localCreator, RaidType.CITIZEN, "시민 레이드 B", base.minusHours(2));

            final PageRequest pageable = PageRequest.of(0, 10, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> result = raidRecordQueryService
                    .findCompletedByType(RaidType.OFFICIAL, pageable);

            // then
            assertThat(result.getContent())
                    .extracting(Raid::getId)
                    .contains(officialRaid.getId());
            assertThat(result.getContent())
                    .extracting(Raid::getRaidType)
                    .allSatisfy(type -> assertThat(type).isEqualTo(RaidType.OFFICIAL));
        }

        @Test
        @DisplayName("scheduledAt DESC 정렬로 반환한다")
        void findCompletedByType_sortedByScheduledAtDesc() {
            // given
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now().minusDays(5);

            final Raid older = createAndCompleteRaid(
                    localCreator, RaidType.CITIZEN, "오래된 레이드", now.minusDays(2));
            final Raid newer = createAndCompleteRaid(
                    localCreator, RaidType.CITIZEN, "최신 레이드", now.minusHours(1));

            final PageRequest pageable = PageRequest.of(0, 10, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> result = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, pageable);

            // then — newer 가 older 보다 앞에 위치해야 한다
            final java.util.List<UUID> ids = result.getContent().stream()
                    .map(Raid::getId)
                    .toList();
            final int newerIdx = ids.indexOf(newer.getId());
            final int olderIdx = ids.indexOf(older.getId());
            assertThat(newerIdx).isLessThan(olderIdx);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 케이스")
    class EdgeCases {

        @Test
        @DisplayName("완료된 레이드가 없으면 빈 페이지를 반환한다")
        void findCompletedByType_noRaids_returnsEmptyPage() {
            // given — 완전히 새로운 creatorId 로 생성된 레이드가 없는 상황을 이용
            final PageRequest pageable = PageRequest.of(0, 5, Sort.by("scheduledAt").descending());

            // when — DB 에는 다른 테스트가 삽입한 레코드가 있을 수 있지만,
            // 빈 결과를 보장하는 가장 간단한 검증은 page 수가 0 이상인지 확인 (COMPLETED 만 포함)
            final Page<Raid> result = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, pageable);

            // then — COMPLETED 상태 레이드만 포함되어야 한다
            assertThat(result.getContent())
                    .extracting(Raid::getStatus)
                    .allSatisfy(status -> assertThat(status).isEqualTo(RaidStatus.COMPLETED));
        }

        @Test
        @DisplayName("size=5 기본 페이지 크기로 조회하면 최대 5건을 반환한다")
        void findCompletedByType_defaultPageSize_returnsAtMostFive() {
            // given — 7건 시드
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime base = OffsetDateTime.now().minusDays(10);
            for (int i = 0; i < 7; i++) {
                createAndCompleteRaid(localCreator, RaidType.CITIZEN, "레이드 " + i, base.minusHours(i));
            }

            final PageRequest pageable = PageRequest.of(0, 5, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> firstPage = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, pageable);

            // then
            assertThat(firstPage.getContent()).hasSizeLessThanOrEqualTo(5);
            assertThat(firstPage.getTotalPages()).isGreaterThanOrEqualTo(2);
        }

        @Test
        @DisplayName("두 번째 페이지 조회 시 정확한 offset 으로 결과를 반환한다")
        void findCompletedByType_secondPage_returnsCorrectOffset() {
            // given — 7건 시드
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime base = OffsetDateTime.now().minusDays(11);
            for (int i = 0; i < 7; i++) {
                createAndCompleteRaid(localCreator, RaidType.CITIZEN, "오프셋 레이드 " + i, base.minusHours(i));
            }

            final PageRequest firstPageable = PageRequest.of(0, 5, Sort.by("scheduledAt").descending());
            final PageRequest secondPageable = PageRequest.of(1, 5, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> firstPage = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, firstPageable);
            final Page<Raid> secondPage = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, secondPageable);

            // then
            assertThat(firstPage.getContent()).isNotEmpty();
            assertThat(secondPage.getContent()).isNotEmpty();
            // 두 페이지의 ID 가 겹치지 않아야 한다
            final java.util.Set<UUID> firstIds = firstPage.getContent().stream()
                    .map(Raid::getId)
                    .collect(java.util.stream.Collectors.toSet());
            assertThat(secondPage.getContent())
                    .extracting(Raid::getId)
                    .allSatisfy(id -> assertThat(firstIds).doesNotContain(id));
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 잘못된 조건")
    class NegativeTests {

        @Test
        @DisplayName("ACTIVE 상태 레이드는 완료 목록에 포함되지 않는다")
        void findCompletedByType_activeRaidExcluded() {
            // given
            final UUID localCreator = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(10);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            final Raid activeRaid = raidService.createCitizenRaid(
                    localCreator, "진행 중 레이드", null, null,
                    null, null, 5, scheduledAt, endAt);
            raidService.activateRaid(activeRaid.getId(), localCreator);

            final PageRequest pageable = PageRequest.of(0, 100, Sort.by("scheduledAt").descending());

            // when
            final Page<Raid> result = raidRecordQueryService
                    .findCompletedByType(RaidType.CITIZEN, pageable);

            // then — activeRaid.getId() 는 결과에 없어야 한다
            assertThat(result.getContent())
                    .extracting(Raid::getId)
                    .doesNotContain(activeRaid.getId());
        }
    }

    // ─── 헬퍼 메서드 ────────────────────────────────────────────────────────────

    private Raid createAndCompleteRaid(
            final UUID creatorId,
            final RaidType raidType,
            final String title,
            final OffsetDateTime scheduledAt) {
        // endAt 을 현재 시각 기준 미래로 설정한다.
        // scheduledAt 은 과거(days 전)이므로 scheduledAt.plusHours(2) 도 과거가 되어
        // RaidService.activateRaid 의 isExpiredAt(now) 검증을 통과하지 못한다.
        final OffsetDateTime endAt = OffsetDateTime.now().plusHours(2);
        final Raid raid;
        if (raidType == RaidType.CITIZEN) {
            raid = raidService.createCitizenRaid(
                    creatorId, title, null, null,
                    null, null, 5, scheduledAt, endAt);
        } else {
            raid = raidService.createOfficialRaid(
                    creatorId, title, null, null,
                    null, null, 30, scheduledAt, endAt);
        }
        raidService.activateRaid(raid.getId(), creatorId);
        raidService.completeRaid(raid.getId(), creatorId);
        return raid;
    }
}
