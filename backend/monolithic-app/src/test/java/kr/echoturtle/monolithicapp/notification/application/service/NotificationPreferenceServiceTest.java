package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationPreferenceInsertRepository;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationPreferenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link NotificationPreferenceService} 단위 테스트.
 *
 * <p>isXxx 조회 메서드가 readOnly 트랜잭션을 사용하며
 * insertDefaultIfAbsent 를 호출하지 않음을 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class NotificationPreferenceServiceTest {

    @Mock
    private NotificationPreferenceRepository preferenceRepository;

    @Mock
    private NotificationPreferenceInsertRepository preferenceInsertRepository;

    private NotificationPreferenceService service;

    @BeforeEach
    void setUp() {
        final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-08T10:00:00Z"), ZoneOffset.UTC);
        this.service = new NotificationPreferenceService(
                this.preferenceRepository,
                this.preferenceInsertRepository,
                fixedClock
        );
    }

    @Nested
    @DisplayName("isRaidStartEnabled")
    class IsRaidStartEnabled {

        @Test
        @DisplayName("설정 row 가 있으면 저장된 값을 반환한다")
        void returnsStoredValueWhenRowExists() {
            // given
            final UUID userId = UUID.randomUUID();
            final NotificationPreference pref = buildPreferenceWithRaidStart(userId, false);
            given(preferenceRepository.findById(userId)).willReturn(Optional.of(pref));

            // when
            final boolean result = service.isRaidStartEnabled(userId);

            // then
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("설정 row 가 없으면 기본값 true 를 반환한다")
        void returnsTrueWhenRowAbsent() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when
            final boolean result = service.isRaidStartEnabled(userId);

            // then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("조회 시 insertDefaultIfAbsent 를 호출하지 않는다")
        void doesNotCallInsertDefaultIfAbsent() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when
            service.isRaidStartEnabled(userId);

            // then
            then(preferenceInsertRepository).should(never()).insertDefaultIfAbsent(any(), any());
        }
    }

    @Nested
    @DisplayName("isRaidCancelledEnabled")
    class IsRaidCancelledEnabled {

        @Test
        @DisplayName("설정 row 가 있으면 저장된 값을 반환한다")
        void returnsStoredValue() {
            // given
            final UUID userId = UUID.randomUUID();
            final NotificationPreference pref = buildDefaultPreference(userId);
            given(preferenceRepository.findById(userId)).willReturn(Optional.of(pref));

            // when
            final boolean result = service.isRaidCancelledEnabled(userId);

            // then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("설정 row 가 없으면 기본값 true 를 반환한다")
        void returnsTrueWhenAbsent() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when / then
            assertThat(service.isRaidCancelledEnabled(userId)).isTrue();
        }

        @Test
        @DisplayName("조회 시 insertDefaultIfAbsent 를 호출하지 않는다")
        void noInsertCalled() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when
            service.isRaidCancelledEnabled(userId);

            // then
            then(preferenceInsertRepository).should(never()).insertDefaultIfAbsent(any(), any());
        }
    }

    @Nested
    @DisplayName("isParticipationApprovedEnabled / isPointsEarnedEnabled / isRaidEndEnabled")
    class OtherIsXxx {

        @Test
        @DisplayName("설정 row 부재 시 모두 기본값 true 를 반환한다")
        void allReturnTrueWhenAbsent() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when / then
            assertThat(service.isParticipationApprovedEnabled(userId)).isTrue();
            assertThat(service.isPointsEarnedEnabled(userId)).isTrue();
            assertThat(service.isRaidEndEnabled(userId)).isTrue();
        }

        @Test
        @DisplayName("조회 메서드들은 insertDefaultIfAbsent 를 한 번도 호출하지 않는다")
        void noInsertCalledForAnyIsXxx() {
            // given
            final UUID userId = UUID.randomUUID();
            given(preferenceRepository.findById(userId)).willReturn(Optional.empty());

            // when
            service.isParticipationApprovedEnabled(userId);
            service.isPointsEarnedEnabled(userId);
            service.isRaidEndEnabled(userId);

            // then
            then(preferenceInsertRepository).should(never()).insertDefaultIfAbsent(any(), any());
        }
    }

    // ──────────────────────── helpers ────────────────────────

    private NotificationPreference buildDefaultPreference(final UUID userId) {
        return NotificationPreference.defaults(userId, OffsetDateTime.now(ZoneOffset.UTC));
    }

    private NotificationPreference buildPreferenceWithRaidStart(final UUID userId, final boolean value) {
        final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        final NotificationPreference pref = NotificationPreference.defaults(userId, now);
        pref.changeRaidStartEnabled(value, now);
        return pref;
    }
}
