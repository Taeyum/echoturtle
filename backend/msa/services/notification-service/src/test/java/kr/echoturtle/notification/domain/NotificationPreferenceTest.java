package kr.echoturtle.notification.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * NotificationPreference 도메인 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("NotificationPreference 도메인 테스트")
class NotificationPreferenceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.now(ZoneOffset.UTC);
    private static final UUID ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    @Nested
    @DisplayName("defaults 팩토리")
    class Defaults {

        @Test
        @DisplayName("Happy: 기본값 생성 시 6 토글이 정책에 따라 초기화된다")
        void defaults_allFieldsCorrectlyInitialized() {
            // when
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);

            // then
            assertThat(pref.isRaidNotificationEnabled()).isTrue();
            assertThat(pref.isPickupNotificationEnabled()).isTrue();
            assertThat(pref.isReportNotificationEnabled()).isTrue();
            assertThat(pref.isSystemNotificationEnabled()).isTrue();
            assertThat(pref.isMarketingEnabled()).isFalse();
            assertThat(pref.isPushNotificationEnabled()).isTrue();
        }

        @Test
        @DisplayName("Happy: defaults 로 생성된 엔티티의 userId 가 올바르다")
        void defaults_userIdIsCorrect() {
            // when
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);

            // then
            assertThat(pref.getUserId()).isEqualTo(USER_ID);
        }

        @Test
        @DisplayName("Negative: id 가 null 이면 NPE 를 던진다")
        void defaults_nullId_throwsNpe() {
            assertThatThrownBy(() -> NotificationPreference.defaults(null, USER_ID, NOW))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("apply 메서드")
    class Apply {

        @Test
        @DisplayName("Happy: 변경된 필드만 적용되고 updatedAt 이 갱신된다")
        void apply_changedFields_updatesCorrectly() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);
            final OffsetDateTime later = NOW.plusSeconds(10);
            final NotificationPreference.PatchCommand cmd = new NotificationPreference.PatchCommand(
                    false, null, null, null, true, null
            );

            // when
            pref.apply(cmd, later);

            // then
            assertThat(pref.isRaidNotificationEnabled()).isFalse();
            assertThat(pref.isMarketingEnabled()).isTrue();
            assertThat(pref.getUpdatedAt()).isEqualTo(later);
        }

        @Test
        @DisplayName("Edge: 모든 필드가 null 인 PatchCommand 이면 updatedAt 이 변경되지 않는다")
        void apply_allNullCommand_doesNotChangeUpdatedAt() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);
            final NotificationPreference.PatchCommand cmd = new NotificationPreference.PatchCommand(
                    null, null, null, null, null, null
            );

            // when
            pref.apply(cmd, NOW.plusSeconds(10));

            // then — 변경 없으므로 updatedAt 그대로
            assertThat(pref.getUpdatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("Edge: pushNotificationEnabled 만 변경하면 다른 필드는 유지된다")
        void apply_onlyPushChanged_otherFieldsUnchanged() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);
            final NotificationPreference.PatchCommand cmd = new NotificationPreference.PatchCommand(
                    null, null, null, null, null, false
            );

            // when
            pref.apply(cmd, NOW.plusSeconds(5));

            // then
            assertThat(pref.isPushNotificationEnabled()).isFalse();
            assertThat(pref.isRaidNotificationEnabled()).isTrue();
            assertThat(pref.isMarketingEnabled()).isFalse();
        }

        @Test
        @DisplayName("Negative: command 가 null 이면 NPE 를 던진다")
        void apply_nullCommand_throwsNpe() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);

            // when & then
            assertThatThrownBy(() -> pref.apply(null, NOW))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("snapshot 메서드")
    class Snapshot {

        @Test
        @DisplayName("Happy: snapshot 은 현재 상태를 반영한 불변 객체를 반환한다")
        void snapshot_returnsCurrentState() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);

            // when
            final NotificationPreference.Snapshot snap = pref.snapshot();

            // then
            assertThat(snap.userId()).isEqualTo(USER_ID);
            assertThat(snap.raidNotificationEnabled()).isTrue();
            assertThat(snap.marketingEnabled()).isFalse();
        }

        @Test
        @DisplayName("Edge: apply 후 snapshot 은 변경된 상태를 반영한다")
        void snapshot_afterApply_reflectsChanges() {
            // given
            final NotificationPreference pref = NotificationPreference.defaults(ID, USER_ID, NOW);
            pref.apply(new NotificationPreference.PatchCommand(
                    null, null, null, null, true, null), NOW.plusSeconds(1));

            // when
            final NotificationPreference.Snapshot snap = pref.snapshot();

            // then
            assertThat(snap.marketingEnabled()).isTrue();
        }
    }
}
