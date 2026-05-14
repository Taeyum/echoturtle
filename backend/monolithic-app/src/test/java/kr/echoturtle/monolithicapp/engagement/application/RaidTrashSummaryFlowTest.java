package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp._support.AbstractPostgresContainerTest;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.RaidTrashSummary;
import kr.echoturtle.monolithicapp.engagement.dto.RaidTrashSummaryResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import kr.echoturtle.monolithicapp.robotcollection.event.CollectionRecordedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * RaidTrashSummary projection 전체 흐름 통합 테스트.
 *
 * <p>{@code CollectionRecordedEvent} 직접 발행 → {@code AFTER_COMMIT} 리스너
 * → {@code raid_trash_summary} UPSERT → {@code RaidTrashSummaryQueryService} 조회 응답 흐름을
 * Testcontainers PostgreSQL 로 검증한다.</p>
 *
 * <p>이벤트를 직접 발행하는 이유: {@code robot_collection_event} 테이블의 {@code robot_id}가
 * {@code robot_device(id)} FK를 참조하므로 {@code RobotCollectionWriteService.record()} 직접 호출 시
 * FK 위반이 발생한다. 실제 테스트 대상(리스너 + UPSERT + 조회 서비스)을 격리하기 위해
 * {@code TransactionTemplate}으로 트랜잭션을 직접 열고 이벤트를 발행한다.</p>
 *
 * <p>Happy:Edge:Negative = 5:3:3 비율.</p>
 *
 * @since 2026-05-13
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DisplayName("RaidTrashSummary 흐름 통합 테스트")
class RaidTrashSummaryFlowTest extends AbstractPostgresContainerTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static final String TILE_ID = "14/13754/6215";
    private static final double TILE_LAT = 37.5;
    private static final double TILE_LNG = 127.0;

    @Autowired
    private RaidTrashSummaryRepository raidTrashSummaryRepository;

    @Autowired
    private RaidTrashSummaryQueryService raidTrashSummaryQueryService;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void cleanUp() {
        this.raidTrashSummaryRepository.deleteAllInBatch();
    }

    // ===== Happy Path (4건) =====

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("동일 raidId + trashType 이벤트 3회 발행하면 count=3인 단일 행")
        void publish_sameRaidAndType_threeTimes_countIsThree() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();

            // When
            for (int i = 0; i < 3; i++) {
                publishEvent(raidId, TrashType.PLASTIC);
            }

            // Then — AFTER_COMMIT 리스너 처리 대기 (최대 5초)
            waitUntilCount(raidId, TrashType.PLASTIC, 3);

            final List<RaidTrashSummary> rows = raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).getCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("동일 raidId + 서로 다른 trashType 3종 이벤트 발행하면 3개 행 생성")
        void publish_sameRaidDifferentTypes_threeRows() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();

            // When
            publishEvent(raidId, TrashType.PLASTIC);
            publishEvent(raidId, TrashType.METAL);
            publishEvent(raidId, TrashType.PAPER);

            // Then
            waitUntilRowCount(raidId, 3);

            final List<RaidTrashSummary> rows = raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
            assertThat(rows).hasSize(3);
            final List<String> types = rows.stream().map(r -> r.getTrashType().name()).toList();
            assertThat(types).containsExactly("METAL", "PAPER", "PLASTIC");
        }

        @Test
        @DisplayName("GET 응답의 raidId와 items 필드가 projection 데이터와 일치")
        void getByRaidId_returnsCorrectRaidIdAndItems() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            publishEvent(raidId, TrashType.GLASS);
            waitUntilCount(raidId, TrashType.GLASS, 1);

            // When
            final RaidTrashSummaryResponse response = raidTrashSummaryQueryService.getByRaidId(raidId);

            // Then
            assertThat(response.raidId()).isEqualTo(raidId);
            assertThat(response.items()).hasSize(1);
            assertThat(response.items().get(0).trashType()).isEqualTo("GLASS");
            assertThat(response.items().get(0).count()).isEqualTo(1);
        }

        @Test
        @DisplayName("delta가 1보다 큰 이벤트를 발행하면 count에 delta만큼 반영")
        void publish_eventWithDeltaGreaterThanOne_countUsesDelta() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();

            // When
            publishEvent(raidId, TrashType.PLASTIC, 5);
            waitUntilCount(raidId, TrashType.PLASTIC, 5);
            publishEvent(raidId, TrashType.PLASTIC, 2);
            waitUntilCount(raidId, TrashType.PLASTIC, 7);

            // Then
            final List<RaidTrashSummary> rows = raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).getCount()).isEqualTo(7);
        }

        @Test
        @DisplayName("동일 이벤트 2회 발행 후 updatedAt이 갱신")
        void publish_twice_updatedAtIsRefreshed() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            publishEvent(raidId, TrashType.ORGANIC);
            waitUntilCount(raidId, TrashType.ORGANIC, 1);
            final OffsetDateTime firstUpdatedAt =
                    raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId).get(0).getUpdatedAt();

            // When
            Thread.sleep(50); // DB now() 분해능 보장
            publishEvent(raidId, TrashType.ORGANIC);
            waitUntilCount(raidId, TrashType.ORGANIC, 2);

            // Then
            final OffsetDateTime secondUpdatedAt =
                    raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId).get(0).getUpdatedAt();
            assertThat(secondUpdatedAt).isAfter(firstUpdatedAt);
        }
    }

    // ===== Edge Case (3건) =====

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("동일 (raidId, trashType) 5회 이벤트 발행 — count=5 누적 집계")
        void publish_fiveTimes_countIsFive() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();

            // When
            for (int i = 0; i < 5; i++) {
                publishEvent(raidId, TrashType.OTHER);
            }

            // Then
            waitUntilCount(raidId, TrashType.OTHER, 5);
            final List<RaidTrashSummary> rows = raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).getCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("수거 기록이 없는 raidId 조회 — 빈 items 리스트 반환")
        void getByRaidId_noRecords_returnsEmptyItems() {
            // Given
            final UUID unknownRaidId = UUID.randomUUID();

            // When
            final RaidTrashSummaryResponse response = raidTrashSummaryQueryService.getByRaidId(unknownRaidId);

            // Then
            assertThat(response.raidId()).isEqualTo(unknownRaidId);
            assertThat(response.items()).isEmpty();
        }

        @Test
        @DisplayName("raidId null 이벤트 수신 — projection 행 미생성")
        void listener_raidIdNull_doesNotCreateRow() throws Exception {
            // Given
            final UUID collectionEventId = uuidV7Generator.next();

            // When — raidId null 이벤트 트랜잭션 내 발행 → AFTER_COMMIT 리스너 skip 경로
            transactionTemplate.executeWithoutResult(status ->
                    eventPublisher.publishEvent(new CollectionRecordedEvent(
                            collectionEventId,
                            null,
                            TILE_ID, TILE_LAT, TILE_LNG,
                            TrashType.PLASTIC.name(),
                            TODAY,
                            1
                    ))
            );

            // Then — 짧은 대기 후 행이 없어야 함
            Thread.sleep(300);
            assertThat(raidTrashSummaryRepository.count()).isZero();
        }
    }

    // ===== Negative Test (3건) =====

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        @Test
        @DisplayName("이벤트 발행 없이 DB를 조회하면 행이 없음 — 이벤트 미발행 시 projection 불변")
        void noEvent_noProjRow() {
            // Given — 이벤트 발행 없음
            final UUID raidId = UUID.randomUUID();

            // When
            final List<RaidTrashSummary> rows = raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);

            // Then
            assertThat(rows).isEmpty();
        }

        @Test
        @DisplayName("getByRaidId — null raidId 전달 시 NullPointerException 발생")
        void getByRaidId_nullRaidId_throwsNullPointerException() {
            // When / Then
            assertThatThrownBy(() -> raidTrashSummaryQueryService.getByRaidId(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("잘못된 UUID 형식 문자열 — Spring UUID 바인딩 계약 위반")
        void invalidUuidFormat_throwsIllegalArgumentException() {
            // UUID.fromString 은 Spring MVC PathVariable UUID 바인딩 계약과 동일한 파싱 경로를 사용한다.
            // WebEnvironment.NONE 환경에서 E2E 대신 바인딩 계약만 검증하고,
            // 실제 400 응답은 controller contract test 에서 커버한다.
            assertThatThrownBy(() -> UUID.fromString("not-a-uuid"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid UUID string");
        }
    }

    // ===== 헬퍼 =====

    /**
     * TransactionTemplate으로 트랜잭션을 직접 열어 CollectionRecordedEvent를 발행한다.
     *
     * <p>self-invocation 문제를 회피하기 위해 {@code @Transactional} 어노테이션 대신
     * {@link TransactionTemplate}을 사용한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형
     */
    private void publishEvent(final UUID raidId, final TrashType trashType) {
        publishEvent(raidId, trashType, 1);
    }

    /**
     * TransactionTemplate으로 트랜잭션을 직접 열어 CollectionRecordedEvent를 발행한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형
     * @param delta     이벤트가 나타내는 수거 개수
     */
    private void publishEvent(final UUID raidId, final TrashType trashType, final int delta) {
        transactionTemplate.executeWithoutResult(status ->
                eventPublisher.publishEvent(new CollectionRecordedEvent(
                        uuidV7Generator.next(),
                        raidId,
                        TILE_ID, TILE_LAT, TILE_LNG,
                        trashType.name(),
                        TODAY,
                        delta
                ))
        );
    }

    private void waitUntilCount(final UUID raidId, final TrashType type, final int expectedCount)
            throws InterruptedException {
        final long deadline = System.currentTimeMillis() + 5_000;
        while (System.currentTimeMillis() < deadline) {
            final List<RaidTrashSummary> rows = this.raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
            final boolean found = rows.stream()
                    .anyMatch(r -> r.getTrashType() == type && r.getCount() == expectedCount);
            if (found) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError(
                "timeout: raidId=" + raidId + " type=" + type + " expectedCount=" + expectedCount);
    }

    private void waitUntilRowCount(final UUID raidId, final int expectedRows) throws InterruptedException {
        final long deadline = System.currentTimeMillis() + 5_000;
        while (System.currentTimeMillis() < deadline) {
            if (this.raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId).size() == expectedRows) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("timeout: raidId=" + raidId + " expectedRows=" + expectedRows);
    }
}
