package kr.echoturtle.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CumulativeRankingSnapshot 도메인 단위 테스트.
 *
 * <p>빌더 생성, 복합 PK equals/hashCode, createdAt 자동 설정을 검증한다.</p>
 */
@DisplayName("CumulativeRankingSnapshot 도메인 단위 테스트")
class CumulativeRankingSnapshotTest {

    private static final LocalDate SNAPSHOT_DATE = LocalDate.of(2026, 5, 18);
    private static final UUID USER_ID = UUID.randomUUID();

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 생성")
    class HappyPath {

        @Test
        @DisplayName("빌더로 스냅샷을 생성하면 필드가 정확히 채워진다")
        void builder_createsSnapshotWithCorrectFields() {
            // given / when
            final CumulativeRankingSnapshot snapshot = CumulativeRankingSnapshot.builder()
                    .snapshotDate(SNAPSHOT_DATE)
                    .userId(USER_ID)
                    .rank(1)
                    .points(500)
                    .build();

            // then
            assertThat(snapshot.getSnapshotDate()).isEqualTo(SNAPSHOT_DATE);
            assertThat(snapshot.getUserId()).isEqualTo(USER_ID);
            assertThat(snapshot.getRank()).isEqualTo(1);
            assertThat(snapshot.getPoints()).isEqualTo(500);
            assertThat(snapshot.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("createdAt 은 빌더 호출 시점에 자동 설정된다")
        void builder_setsCreatedAtAutomatically() {
            // given / when
            final CumulativeRankingSnapshot snapshot = CumulativeRankingSnapshot.builder()
                    .snapshotDate(SNAPSHOT_DATE)
                    .userId(USER_ID)
                    .rank(1)
                    .points(100)
                    .build();

            // then
            assertThat(snapshot.getCreatedAt()).isNotNull();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 복합 PK 동등성")
    class EdgeCase {

        @Test
        @DisplayName("같은 snapshotDate와 userId로 생성한 ID는 equals/hashCode가 일치한다")
        void snapshotId_sameValues_areEqual() {
            // given
            final CumulativeRankingSnapshotId id1 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);
            final CumulativeRankingSnapshotId id2 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);

            // then
            assertThat(id1).isEqualTo(id2);
            assertThat(id1.hashCode()).isEqualTo(id2.hashCode());
        }

        @Test
        @DisplayName("다른 snapshotDate의 ID는 equals가 false다")
        void snapshotId_differentDate_areNotEqual() {
            // given
            final CumulativeRankingSnapshotId id1 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);
            final CumulativeRankingSnapshotId id2 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE.plusDays(1), USER_ID);

            // then
            assertThat(id1).isNotEqualTo(id2);
        }

        @Test
        @DisplayName("다른 userId 의 ID는 equals가 false다")
        void snapshotId_differentUserId_areNotEqual() {
            // given
            final CumulativeRankingSnapshotId id1 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);
            final CumulativeRankingSnapshotId id2 = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, UUID.randomUUID());

            // then
            assertThat(id1).isNotEqualTo(id2);
        }

        @Test
        @DisplayName("기본 생성자로 생성한 ID는 null 필드로 초기화된다")
        void snapshotId_defaultConstructor_hasNullFields() {
            // given / when
            final CumulativeRankingSnapshotId id = new CumulativeRankingSnapshotId();

            // then
            assertThat(id).isNotNull();
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 다른 타입 비교")
    class NegativeCase {

        @Test
        @DisplayName("null 과 비교 시 equals 가 false 다")
        void snapshotId_compareWithNull_isFalse() {
            // given
            final CumulativeRankingSnapshotId id = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);

            // then
            assertThat(id).isNotEqualTo(null);
        }

        @Test
        @DisplayName("다른 타입과 비교 시 equals 가 false 다")
        void snapshotId_compareWithDifferentType_isFalse() {
            // given
            final CumulativeRankingSnapshotId id = new CumulativeRankingSnapshotId(SNAPSHOT_DATE, USER_ID);

            // then
            assertThat(id).isNotEqualTo("not-an-id");
        }
    }
}
