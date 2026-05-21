package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CumulativeOfficialParticipantsCountService} 단위 테스트.
 *
 * <p>Repository mock 을 주입하여 집계 위임 로직과 상태 목록 파라미터를 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CumulativeOfficialParticipantsCountService 단위 테스트")
class CumulativeOfficialParticipantsCountServiceTest {

    @Mock
    private EngagementParticipationRepository participationRepository;

    private CumulativeOfficialParticipantsCountService service;

    @BeforeEach
    void setUp() {
        this.service = new CumulativeOfficialParticipantsCountService(this.participationRepository);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 집계 시나리오")
    class HappyCase {

        @Test
        @DisplayName("Repository 가 1000 반환 시 1000 그대로 반환")
        void countOfficialParticipants_정상값_반환() {
            // given
            when(participationRepository.countByRaidTypeAndStatusIn(
                    eq(RaidType.OFFICIAL),
                    eq(CumulativeOfficialParticipantsCountService.ACTIVE_PARTICIPATION_STATUSES)
            )).thenReturn(1000L);

            // when
            final long result = service.countOfficialParticipants();

            // then
            assertThat(result).isEqualTo(1000L);
        }

        @Test
        @DisplayName("countOfficialParticipants 호출 시 OFFICIAL raidType + ACTIVE_STATUSES 로 Repository 위임")
        void countOfficialParticipants_올바른파라미터로_Repository호출() {
            // given
            final List<ParticipationStatus> expectedStatuses = List.of(
                    ParticipationStatus.APPLIED,
                    ParticipationStatus.VERIFIED,
                    ParticipationStatus.COMPLETED
            );
            when(participationRepository.countByRaidTypeAndStatusIn(
                    eq(RaidType.OFFICIAL),
                    eq(expectedStatuses)
            )).thenReturn(42L);

            // when
            service.countOfficialParticipants();

            // then — Repository 호출 파라미터 검증
            verify(participationRepository).countByRaidTypeAndStatusIn(
                    eq(RaidType.OFFICIAL),
                    eq(expectedStatuses)
            );
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("Repository 가 0 반환 시 0 그대로 반환 — 초기 상태")
        void countOfficialParticipants_0_반환() {
            // given
            when(participationRepository.countByRaidTypeAndStatusIn(
                    eq(RaidType.OFFICIAL),
                    eq(CumulativeOfficialParticipantsCountService.ACTIVE_PARTICIPATION_STATUSES)
            )).thenReturn(0L);

            // when
            final long result = service.countOfficialParticipants();

            // then
            assertThat(result).isEqualTo(0L);
        }

        @Test
        @DisplayName("ACTIVE_PARTICIPATION_STATUSES 가 APPLIED/VERIFIED/COMPLETED 3종만 포함하여 CANCELLED 제외")
        void activeParticipationStatuses_cancelled_미포함() {
            // when / then — CANCELLED 는 집계 대상에서 제외되어야 한다
            assertThat(CumulativeOfficialParticipantsCountService.ACTIVE_PARTICIPATION_STATUSES)
                    .containsExactlyInAnyOrder(
                            ParticipationStatus.APPLIED,
                            ParticipationStatus.VERIFIED,
                            ParticipationStatus.COMPLETED)
                    .doesNotContain(ParticipationStatus.CANCELLED);
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 전파 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("Repository 예외 시 그대로 전파 — 서비스가 예외를 삼키지 않음")
        void countOfficialParticipants_repository예외_전파() {
            // given
            when(participationRepository.countByRaidTypeAndStatusIn(
                    eq(RaidType.OFFICIAL),
                    eq(CumulativeOfficialParticipantsCountService.ACTIVE_PARTICIPATION_STATUSES)
            )).thenThrow(new RuntimeException("DB 연결 실패"));

            // when / then
            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> service.countOfficialParticipants()
            ).isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("DB 연결 실패");
        }
    }
}
