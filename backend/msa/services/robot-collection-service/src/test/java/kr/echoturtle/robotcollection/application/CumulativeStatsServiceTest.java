package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionCumulativeQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CumulativeStatsService} 단위 테스트.
 *
 * <p>Mockito 기반으로 {@link TrashDetectionCumulativeQuery} 의존성을 격리한다.
 * Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CumulativeStatsService 단위 테스트")
class CumulativeStatsServiceTest {

    @Mock
    TrashDetectionCumulativeQuery cumulativeQuery;

    @InjectMocks
    CumulativeStatsService sut;

    // ─── Happy Path (40%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: countOfficialCollected 정상 시나리오")
    class CountOfficialCollectedHappy {

        @Test
        @DisplayName("query 가 양수를 반환하면 그대로 전달된다")
        void 양수_집계_그대로_전달() {
            // given
            when(cumulativeQuery.countOfficialCollected()).thenReturn(42L);

            // when
            final long result = sut.countOfficialCollected();

            // then
            assertThat(result).isEqualTo(42L);
            verify(cumulativeQuery).countOfficialCollected();
        }

        @Test
        @DisplayName("query 가 큰 수를 반환해도 그대로 전달된다")
        void 큰_수_전달() {
            // given
            when(cumulativeQuery.countOfficialCollected()).thenReturn(1_000_000L);

            // when
            final long result = sut.countOfficialCollected();

            // then
            assertThat(result).isEqualTo(1_000_000L);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCases {

        @Test
        @DisplayName("query 가 0 을 반환하면 0 이 그대로 전달된다")
        void 빈_데이터_0_반환() {
            // given
            when(cumulativeQuery.countOfficialCollected()).thenReturn(0L);

            // when
            final long result = sut.countOfficialCollected();

            // then
            assertThat(result).isZero();
        }

        @Test
        @DisplayName("query 가 1 을 반환하면 최솟값 1 이 그대로 전달된다")
        void 최솟값_1_전달() {
            // given
            when(cumulativeQuery.countOfficialCollected()).thenReturn(1L);

            // when
            final long result = sut.countOfficialCollected();

            // then
            assertThat(result).isEqualTo(1L);
        }

        @Test
        @DisplayName("query 가 Long.MAX_VALUE 를 반환해도 오버플로우 없이 전달된다")
        void Long_MAX_VALUE_전달() {
            // given
            when(cumulativeQuery.countOfficialCollected()).thenReturn(Long.MAX_VALUE);

            // when
            final long result = sut.countOfficialCollected();

            // then
            assertThat(result).isEqualTo(Long.MAX_VALUE);
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 전파 시나리오")
    class NegativeCases {

        @Test
        @DisplayName("query 에서 RuntimeException 이 발생하면 그대로 전파된다")
        void query_RuntimeException_전파() {
            // given
            when(cumulativeQuery.countOfficialCollected())
                    .thenThrow(new RuntimeException("DB 연결 오류"));

            // when & then
            assertThatThrownBy(() -> sut.countOfficialCollected())
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("DB 연결 오류");
        }

        @Test
        @DisplayName("query 에서 IllegalStateException 이 발생하면 그대로 전파된다")
        void query_IllegalStateException_전파() {
            // given
            when(cumulativeQuery.countOfficialCollected())
                    .thenThrow(new IllegalStateException("예외 발생"));

            // when & then
            assertThatThrownBy(() -> sut.countOfficialCollected())
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
