package kr.echoturtle.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Raid 도메인 엔티티 단위 테스트.
 */
@DisplayName("Raid 도메인 단위 테스트")
class RaidTest {

    private static Raid scheduledRaid() {
        return Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusHours(4))
                .endAt(OffsetDateTime.now().plusHours(6))
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 상태 전이")
    class HappyPath {

        @Test
        @DisplayName("activate — SCHEDULED → ACTIVE 전이에 성공한다")
        void activate_scheduledRaid_becomesActive() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime now = OffsetDateTime.now();

            // when
            raid.activate(now);

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.ACTIVE);
            assertThat(raid.getStartAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("complete — ACTIVE → COMPLETED 전이에 성공한다")
        void complete_activeRaid_becomesCompleted() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime startAt = OffsetDateTime.now().minusHours(1);
            final OffsetDateTime endAt = OffsetDateTime.now();
            raid.activate(startAt);

            // when
            raid.complete(endAt);

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.COMPLETED);
            assertThat(raid.getEndAt()).isEqualTo(endAt);
        }

        @Test
        @DisplayName("cancel — SCHEDULED → CANCELLED 전이에 성공한다")
        void cancel_scheduledRaid_becomesCancelled() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime cancelledAt = OffsetDateTime.now();

            // when
            raid.cancel(cancelledAt);

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.CANCELLED);
            assertThat(raid.getCancelledAt()).isEqualTo(cancelledAt);
        }

        @Test
        @DisplayName("issueActiveQrTokenHash — ACTIVE 상태에서 QR 토큰을 발급한다")
        void issueQrToken_activeRaid_success() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());
            final OffsetDateTime issuedAt = OffsetDateTime.now();
            final OffsetDateTime expiresAt = issuedAt.plusMinutes(30);

            // when
            raid.issueActiveQrTokenHash("hash123", "/qr?token=abc", issuedAt, expiresAt);

            // then
            assertThat(raid.getActiveQrTokenHash()).isEqualTo("hash123");
            assertThat(raid.getActiveQrIssuedAt()).isEqualTo(issuedAt);
            assertThat(raid.getActiveQrExpiresAt()).isEqualTo(expiresAt);
        }

        @Test
        @DisplayName("clearActiveQrToken — QR 토큰을 모두 null 로 초기화한다")
        void clearQrToken_clearsAllQrFields() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());
            raid.issueActiveQrTokenHash("hash", "/qr?token=abc", OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));

            // when
            raid.clearActiveQrToken();

            // then
            assertThat(raid.getActiveQrTokenHash()).isNull();
            assertThat(raid.getActiveQrIssuedAt()).isNull();
            assertThat(raid.getActiveQrExpiresAt()).isNull();
        }

        @Test
        @DisplayName("updateCitizenInfo — CITIZEN 레이드 정보를 부분 수정한다")
        void updateCitizenInfo_citizenRaid_updatesNonNullFields() {
            // given
            final Raid raid = scheduledRaid();

            // when
            raid.updateCitizenInfo("새 제목", null, null, null, null, 50, null, null);

            // then
            assertThat(raid.getTitle()).isEqualTo("새 제목");
            assertThat(raid.getCapacity()).isEqualTo(50);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("canActivateAt — 예정 시각 30분 전이면 true 를 반환한다")
        void canActivateAt_withinWindow_returnsTrue() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime justBeforeWindow = raid.getScheduledAt().minusMinutes(30);

            // when & then
            assertThat(raid.canActivateAt(justBeforeWindow)).isTrue();
        }

        @Test
        @DisplayName("canActivateAt — 예정 시각 30분 초과 전이면 false 를 반환한다")
        void canActivateAt_outsideWindow_returnsFalse() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime tooEarly = raid.getScheduledAt().minusMinutes(31);

            // when & then
            assertThat(raid.canActivateAt(tooEarly)).isFalse();
        }

        @Test
        @DisplayName("canCancelAt — 예정 시각 3시간 전이면 true 를 반환한다")
        void canCancelAt_beforeDeadline_returnsTrue() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime justBeforeDeadline = raid.getScheduledAt().minusHours(3).minusSeconds(1);

            // when & then
            assertThat(raid.canCancelAt(justBeforeDeadline)).isTrue();
        }

        @Test
        @DisplayName("hasUsableActiveQrSessionAt — 만료 시각 직전이면 true 를 반환한다")
        void hasUsableQrSession_justBeforeExpiry_returnsTrue() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());
            final OffsetDateTime issuedAt = OffsetDateTime.now();
            final OffsetDateTime expiresAt = issuedAt.plusMinutes(30);
            raid.issueActiveQrTokenHash("hash", "/qr?token=abc", issuedAt, expiresAt);

            // when & then
            assertThat(raid.hasUsableActiveQrSessionAt(expiresAt.minusSeconds(1))).isTrue();
        }

        @Test
        @DisplayName("isExpiredAt — endAt 이 지났고 COMPLETED 가 아니면 true 를 반환한다")
        void isExpiredAt_pastEndAt_notCompleted_returnsTrue() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now().minusHours(3));
            final OffsetDateTime pastEndAt = raid.getScheduledAt().plusHours(2).minusHours(3);

            // when & then
            assertThat(raid.isExpiredAt(OffsetDateTime.now().plusHours(10))).isTrue();
        }

        @Test
        @DisplayName("canChatAt — COMPLETED 후 6시간 이내이면 true 를 반환한다")
        void canChatAt_withinGracePeriod_returnsTrue() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now().minusHours(2));
            raid.complete(OffsetDateTime.now().minusHours(1));
            final OffsetDateTime withinGrace = raid.getEndAt().plusHours(5);

            // when & then
            assertThat(raid.canChatAt(withinGrace)).isTrue();
        }

        @Test
        @DisplayName("isDelayedAt — SCHEDULED 상태이고 예정 시각이 지났으면 true 를 반환한다")
        void isDelayedAt_scheduledAndPastScheduledAt_returnsTrue() {
            // given
            final Raid raid = Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.OFFICIAL)
                    .title("지연 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(1))
                    .endAt(OffsetDateTime.now().plusHours(1))
                    .build();

            // when & then
            assertThat(raid.isDelayedAt(OffsetDateTime.now())).isTrue();
        }

        @Test
        @DisplayName("cancel — ACTIVE 상태에서도 취소 가능하며 QR 토큰이 초기화된다")
        void cancel_activeRaid_clearsQrToken() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());
            raid.issueActiveQrTokenHash("hash", "/qr?token=abc", OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));

            // when
            raid.cancel(OffsetDateTime.now());

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.CANCELLED);
            assertThat(raid.getActiveQrTokenHash()).isNull();
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("activate — ACTIVE 상태에서 activate 하면 IllegalStateException 을 던진다")
        void activate_alreadyActive_throwsIllegalState() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> raid.activate(OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_002");
        }

        @Test
        @DisplayName("complete — SCHEDULED 상태에서 complete 하면 IllegalStateException 을 던진다")
        void complete_scheduledRaid_throwsIllegalState() {
            // given
            final Raid raid = scheduledRaid();

            // when & then
            assertThatThrownBy(() -> raid.complete(OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_002");
        }

        @Test
        @DisplayName("cancel — COMPLETED 상태에서 cancel 하면 IllegalStateException 을 던진다")
        void cancel_completedRaid_throwsIllegalState() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now().minusHours(1));
            raid.complete(OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> raid.cancel(OffsetDateTime.now()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_002");
        }

        @Test
        @DisplayName("issueActiveQrTokenHash — SCHEDULED 상태에서 QR 발급 시 IllegalStateException 을 던진다")
        void issueQrToken_notActive_throwsIllegalState() {
            // given
            final Raid raid = scheduledRaid();
            final OffsetDateTime now = OffsetDateTime.now();

            // when & then
            assertThatThrownBy(() -> raid.issueActiveQrTokenHash("hash", "/qr?token=abc", now, now.plusMinutes(30)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_009");
        }

        @Test
        @DisplayName("issueActiveQrTokenHash — expiresAt 이 issuedAt 이전이면 IllegalArgumentException 을 던진다")
        void issueQrToken_invalidExpiry_throwsIllegalArgument() {
            // given
            final Raid raid = scheduledRaid();
            raid.activate(OffsetDateTime.now());
            final OffsetDateTime now = OffsetDateTime.now();

            // when & then
            assertThatThrownBy(() -> raid.issueActiveQrTokenHash("hash", "/qr?token=abc", now, now.minusSeconds(1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("updateCitizenInfo — OFFICIAL 레이드 수정 시 IllegalStateException 을 던진다")
        void updateCitizenInfo_officialRaid_throwsIllegalState() {
            // given
            final Raid raid = Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.OFFICIAL)
                    .title("공식 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().plusHours(4))
                    .endAt(OffsetDateTime.now().plusHours(6))
                    .build();

            // when & then
            assertThatThrownBy(() -> raid.updateCitizenInfo("새 제목", null, null, null, null, null, null, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ENG_003");
        }
    }
}
