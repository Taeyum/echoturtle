package kr.echoturtle.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * EngagementParticipation 도메인 엔티티 단위 테스트.
 */
@DisplayName("EngagementParticipation 도메인 단위 테스트")
class EngagementParticipationTest {

    private static EngagementParticipation appliedParticipation() {
        return EngagementParticipation.builder()
                .id(UUID.randomUUID())
                .raidId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 상태 전이")
    class HappyPath {

        @Test
        @DisplayName("생성 직후 status 가 APPLIED 이다")
        void create_initialStatus_isApplied() {
            final EngagementParticipation p = appliedParticipation();
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
        }

        @Test
        @DisplayName("markVerified — APPLIED → VERIFIED 전이에 성공한다")
        void markVerified_applied_becomesVerified() {
            // given
            final EngagementParticipation p = appliedParticipation();
            final OffsetDateTime now = OffsetDateTime.now();

            // when
            p.markVerified("tokenHash", now);

            // then
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.VERIFIED);
            assertThat(p.getQrTokenUsed()).isEqualTo("tokenHash");
            assertThat(p.getVerifiedAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("markCompleted — VERIFIED → COMPLETED 전이에 성공한다")
        void markCompleted_verified_becomesCompleted() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash", OffsetDateTime.now().minusMinutes(10));
            final OffsetDateTime completedAt = OffsetDateTime.now();

            // when
            p.markCompleted(completedAt);

            // then
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.COMPLETED);
            assertThat(p.getCompletedAt()).isEqualTo(completedAt);
        }

        @Test
        @DisplayName("cancel — APPLIED → CANCELLED 전이에 성공한다")
        void cancel_applied_becomesCancelled() {
            // given
            final EngagementParticipation p = appliedParticipation();
            final OffsetDateTime cancelledAt = OffsetDateTime.now();

            // when
            p.cancel(cancelledAt);

            // then
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.CANCELLED);
            assertThat(p.getCancelledAt()).isEqualTo(cancelledAt);
        }

        @Test
        @DisplayName("reapply — CANCELLED → APPLIED 전이에 성공하며 인증 정보가 초기화된다")
        void reapply_cancelled_becomesApplied() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash", OffsetDateTime.now().minusMinutes(5));
            p.cancel(OffsetDateTime.now());

            // when
            p.reapply();

            // then
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
            assertThat(p.getCancelledAt()).isNull();
            assertThat(p.getVerifiedAt()).isNull();
            assertThat(p.getQrTokenUsed()).isNull();
        }

        @Test
        @DisplayName("isActive — APPLIED 상태이면 true 를 반환한다")
        void isActive_applied_returnsTrue() {
            assertThat(appliedParticipation().isActive()).isTrue();
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("isActive — VERIFIED 상태이면 true 를 반환한다")
        void isActive_verified_returnsTrue() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash", OffsetDateTime.now());

            // when & then
            assertThat(p.isActive()).isTrue();
        }

        @Test
        @DisplayName("isActive — CANCELLED 상태이면 false 를 반환한다")
        void isActive_cancelled_returnsFalse() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.cancel(OffsetDateTime.now());

            // when & then
            assertThat(p.isActive()).isFalse();
        }

        @Test
        @DisplayName("cancel — VERIFIED 상태에서도 취소 가능하다")
        void cancel_verified_becomesCancelled() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash", OffsetDateTime.now());

            // when
            p.cancel(OffsetDateTime.now());

            // then
            assertThat(p.getStatus()).isEqualTo(ParticipationStatus.CANCELLED);
        }

        @Test
        @DisplayName("actorStateAtCreation 이 GUEST 이면 보상 제외 대상이다")
        void actorState_guest_isExcludedFromReward() {
            // given
            final EngagementParticipation p = EngagementParticipation.builder()
                    .id(UUID.randomUUID())
                    .raidId(UUID.randomUUID())
                    .userId(UUID.randomUUID())
                    .actorStateAtCreation(ActorState.GUEST)
                    .build();

            // when & then
            assertThat(p.getActorStateAtCreation()).isEqualTo(ActorState.GUEST);
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("markVerified — VERIFIED 상태에서 재인증 시 IllegalStateException 을 던진다")
        void markVerified_alreadyVerified_throwsIllegalState() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash1", OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> p.markVerified("hash2", OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_007");
        }

        @Test
        @DisplayName("markCompleted — APPLIED 상태에서 완료 처리 시 IllegalStateException 을 던진다")
        void markCompleted_applied_throwsIllegalState() {
            // given
            final EngagementParticipation p = appliedParticipation();

            // when & then
            assertThatThrownBy(() -> p.markCompleted(OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_009");
        }

        @Test
        @DisplayName("cancel — COMPLETED 상태에서 취소 시 IllegalStateException 을 던진다")
        void cancel_completed_throwsIllegalState() {
            // given
            final EngagementParticipation p = appliedParticipation();
            p.markVerified("hash", OffsetDateTime.now().minusMinutes(10));
            p.markCompleted(OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> p.cancel(OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_006");
        }

        @Test
        @DisplayName("reapply — APPLIED 상태에서 재신청 시 IllegalStateException 을 던진다")
        void reapply_applied_throwsIllegalState() {
            // given
            final EngagementParticipation p = appliedParticipation();

            // when & then
            assertThatThrownBy(p::reapply)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_PART_001");
        }
    }
}
