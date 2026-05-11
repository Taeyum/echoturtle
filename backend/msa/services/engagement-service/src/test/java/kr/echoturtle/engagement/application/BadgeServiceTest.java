package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * BadgeService 단위 테스트.
 *
 * <p>BadgeService 는 BadgeRepository 조회를 위임하는 Thin Facade 이므로
 * 위임 정확성과 반환값 동일성을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("BadgeService 단위 테스트")
class BadgeServiceTest {

    @Mock
    BadgeRepository badgeRepository;

    @InjectMocks
    BadgeService badgeService;

    /** pointThreshold 지정 뱃지 픽스처를 반환한다. */
    private static Badge badge(final int threshold) {
        return Badge.builder()
                .id(UUID.randomUUID())
                .code("BADGE_" + threshold)
                .title("뱃지 " + threshold)
                .pointThreshold(threshold)
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 뱃지 목록 조회")
    class HappyPath {

        @Test
        @DisplayName("getAll — 복수 뱃지 목록을 Repository 반환값 그대로 반환한다")
        void getAll_multipleBadges_returnsAll() {
            // given
            final List<Badge> badges = List.of(badge(100), badge(200), badge(500));
            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(badges);

            // when
            final List<Badge> result = badgeService.getAll();

            // then
            assertThat(result).hasSize(3);
            assertThat(result).isSameAs(badges);
        }

        @Test
        @DisplayName("getAll — Repository가 빈 목록을 반환하면 빈 목록을 그대로 반환한다")
        void getAll_empty_returnsEmptyList() {
            // given
            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of());

            // when
            final List<Badge> result = badgeService.getAll();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("getAll — 단일 뱃지만 있을 때 단일 항목을 반환한다")
        void getAll_singleBadge_returnsSingleItem() {
            // given
            final Badge single = badge(100);
            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of(single));

            // when
            final List<Badge> result = badgeService.getAll();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCode()).isEqualTo("BADGE_100");
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 위임 검증")
    class EdgeCases {

        @Test
        @DisplayName("getAll — findAllByOrderByPointThresholdAsc 메서드를 정확히 1회 호출한다")
        void getAll_delegatesToRepository_exactlyOnce() {
            // given
            when(badgeRepository.findAllByOrderByPointThresholdAsc()).thenReturn(List.of());

            // when
            badgeService.getAll();

            // then
            verify(badgeRepository).findAllByOrderByPointThresholdAsc();
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("getAll — Repository가 RuntimeException을 던지면 그대로 전파한다")
        void getAll_repositoryThrows_propagatesException() {
            // given
            when(badgeRepository.findAllByOrderByPointThresholdAsc())
                    .thenThrow(new RuntimeException("DB 연결 실패"));

            // when & then
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> badgeService.getAll())
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("DB 연결 실패");
        }
    }
}
