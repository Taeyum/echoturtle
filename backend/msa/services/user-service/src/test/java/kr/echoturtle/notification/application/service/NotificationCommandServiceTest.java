package kr.echoturtle.notification.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.notification.api.dto.NotificationPreferencePatchRequest;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.domain.NotificationPreference;
import kr.echoturtle.notification.domain.NotificationType;
import kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceRepository;
import kr.echoturtle.notification.infrastructure.persistence.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link NotificationCommandService} produce() dedup 분기 단위 테스트.
 *
 * <p>Happy Path: 정상 알림 생성 + envelopeId 매핑 검증.
 * Edge Case: 수신 설정 비활성화 시 skip / actionUrl null 허용.
 * Negative: 사전 existsBy hit → silent skip + 메트릭 / race window 의 unique violation propagation.</p>
 *
 * @since 2026-05-15
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationCommandService produce() dedup 분기 테스트")
class NotificationCommandServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationPreferenceRepository preferenceRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private OutboxPublisher outboxPublisher;

    @Mock
    private Clock clock;

    private SimpleMeterRegistry meterRegistry;
    private NotificationCommandService service;

    private static final UUID ENVELOPE_ID = UUID.randomUUID();
    private static final UUID RECIPIENT_ID = UUID.randomUUID();
    private static final UUID NOTIFICATION_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        this.meterRegistry = new SimpleMeterRegistry();
        this.service = new NotificationCommandService(
            this.notificationRepository,
            this.preferenceRepository,
            this.uuidV7Generator,
            this.meterRegistry,
            this.outboxPublisher,
            this.clock
        );
    }

    // =========================================================
    // Happy Path
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 알림 생성")
    class HappyPath {

        @Test
        @DisplayName("수신 설정이 활성화되고 사전 dedup 가 miss 면 save 가 호출되고 envelopeId 가 entity 에 매핑된다")
        void produce_withActivePreference_savesNotificationWithEnvelopeId() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                eq(ENVELOPE_ID), eq(RECIPIENT_ID), eq(NotificationType.RAID_COMPLETED)))
                .willReturn(false);
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(notificationRepository.save(any(Notification.class)))
                .willAnswer(inv -> inv.getArgument(0));

            // When
            service.produce(ENVELOPE_ID, RECIPIENT_ID, NotificationType.RAID_COMPLETED,
                "제목", "본문", "/raids/123");

            // Then
            ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
            verify(notificationRepository).save(captor.capture());
            Notification saved = captor.getValue();
            assertThat(saved.getId()).isEqualTo(NOTIFICATION_ID);
            assertThat(saved.getEnvelopeId()).isEqualTo(ENVELOPE_ID);
            assertThat(saved.getRecipientId()).isEqualTo(RECIPIENT_ID);
            assertThat(saved.getNotificationType()).isEqualTo(NotificationType.RAID_COMPLETED);
        }

        @Test
        @DisplayName("수신 설정이 없는 경우 기본 설정(모두 활성)으로 lazy insert 후 알림을 생성한다")
        void produce_noPreference_createsDefaultAndSavesNotification() {
            // Given
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
            given(preferenceRepository.save(any(NotificationPreference.class)))
                .willAnswer(inv -> inv.getArgument(0));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                eq(ENVELOPE_ID), eq(RECIPIENT_ID), eq(NotificationType.RAID_CANCELLED)))
                .willReturn(false);
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(notificationRepository.save(any(Notification.class)))
                .willAnswer(inv -> inv.getArgument(0));

            // When
            service.produce(ENVELOPE_ID, RECIPIENT_ID, NotificationType.RAID_CANCELLED,
                "취소됨", "레이드 취소", "/raids/456");

            // Then
            verify(preferenceRepository).save(any(NotificationPreference.class));
            verify(notificationRepository).save(any(Notification.class));
        }
    }

    // =========================================================
    // Edge Case
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("수신 설정에서 해당 알림 유형이 비활성화된 경우 repository.save 가 호출되지 않는다")
        void produce_disabledType_doesNotSave() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            pref.updateRaidEvents(false);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));

            // When
            service.produce(ENVELOPE_ID, RECIPIENT_ID, NotificationType.RAID_COMPLETED,
                "제목", "본문", null);

            // Then
            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("actionUrl 이 null 이어도 정상적으로 알림을 생성한다")
        void produce_nullActionUrl_savesNotification() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                any(UUID.class), any(UUID.class), eq(NotificationType.SYSTEM)))
                .willReturn(false);
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(notificationRepository.save(any(Notification.class)))
                .willAnswer(inv -> inv.getArgument(0));

            // When / Then
            assertThatNoException()
                .isThrownBy(() -> service.produce(ENVELOPE_ID, RECIPIENT_ID,
                    NotificationType.SYSTEM, "시스템 알림", "본문", null));

            verify(notificationRepository).save(any(Notification.class));
        }
    }

    // =========================================================
    // Negative Test
    // =========================================================

    @Nested
    @DisplayName("Negative Test — dedup 중복 차단")
    class NegativeTest {

        @Test
        @DisplayName("사전 existsBy 가 true 인 경우 save 가 호출되지 않고 silent return 한다")
        void produce_preExistsCheckHits_skipsSaveSilently() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                eq(ENVELOPE_ID), eq(RECIPIENT_ID), eq(NotificationType.RAID_COMPLETED)))
                .willReturn(true);

            // When / Then — 예외가 외부로 전파되지 않는다
            assertThatNoException()
                .isThrownBy(() -> service.produce(ENVELOPE_ID, RECIPIENT_ID,
                    NotificationType.RAID_COMPLETED, "제목", "본문", null));

            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("사전 existsBy 가 true 인 경우 notification_dedup_skip_total 카운터가 증가한다")
        void produce_preExistsCheckHits_incrementsDedupCounter() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                eq(ENVELOPE_ID), eq(RECIPIENT_ID), eq(NotificationType.RAID_COMPLETED)))
                .willReturn(true);

            // When
            service.produce(ENVELOPE_ID, RECIPIENT_ID, NotificationType.RAID_COMPLETED,
                "제목", "본문", null);

            // Then
            Counter counter = meterRegistry.find("notification_dedup_skip_total")
                .tag("type", NotificationType.RAID_COMPLETED.name())
                .counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("dedup skip 이 두 번 발생하면 카운터가 2 가 된다")
        void produce_twoSkips_counterIsTwo() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(any(UUID.class))).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                any(UUID.class), any(UUID.class), eq(NotificationType.RAID_CANCELLED)))
                .willReturn(true);

            UUID otherRecipient = UUID.randomUUID();

            // When — 서로 다른 recipient 에게 동일 envelopeId 로 두 번 produce
            service.produce(ENVELOPE_ID, RECIPIENT_ID, NotificationType.RAID_CANCELLED,
                "취소됨", "본문", null);
            service.produce(ENVELOPE_ID, otherRecipient, NotificationType.RAID_CANCELLED,
                "취소됨", "본문", null);

            // Then
            Counter counter = meterRegistry.find("notification_dedup_skip_total")
                .tag("type", NotificationType.RAID_CANCELLED.name())
                .counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(2.0);
        }

        @Test
        @DisplayName("race window — 사전 check miss 후 save 에서 unique violation 발생 시 propagate 된다")
        void produce_raceWindow_uniqueViolationPropagates() {
            // Given — 사전 check 시점에는 miss, 그러나 INSERT 시점에 다른 transaction 이 먼저 commit
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(notificationRepository.existsByEnvelopeIdAndRecipientIdAndNotificationType(
                eq(ENVELOPE_ID), eq(RECIPIENT_ID), eq(NotificationType.RAID_COMPLETED)))
                .willReturn(false);
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            willThrow(new DataIntegrityViolationException("race window unique violation"))
                .given(notificationRepository).save(any(Notification.class));

            // When / Then — race window 의 unique violation 은 Kafka 재배달이 흡수하도록 propagate
            assertThatThrownBy(() -> service.produce(ENVELOPE_ID, RECIPIENT_ID,
                NotificationType.RAID_COMPLETED, "제목", "본문", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    // =========================================================
    // patchPreference — full snapshot Outbox 단일 발행 단위 테스트
    // =========================================================

    @Nested
    @DisplayName("patchPreference — 단일 transaction + Outbox 단일 발행")
    class PatchPreference {

        @Test
        @DisplayName("Happy: 단일 필드 patch (webPushEnabled) — 도메인 변경 + OutboxPublisher 1회 호출")
        void patchPreference_webPushOnly_updatesAndPublishesOnce() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(clock.instant()).willReturn(java.time.Instant.now());
            given(clock.getZone()).willReturn(java.time.ZoneOffset.UTC);

            // When
            service.patchPreference(RECIPIENT_ID,
                new NotificationPreferencePatchRequest(null, null, null, false));

            // Then — webPushEnabled 만 false, 나머지 기본값 유지
            assertThat(pref.isWebPushEnabled()).isFalse();
            assertThat(pref.isRaidEventsEnabled()).isTrue();
            assertThat(pref.isChatEventsEnabled()).isTrue();
            assertThat(pref.isSystemEnabled()).isTrue();

            // Then — OutboxPublisher.publish 정확히 1회
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: 다중 필드 patch (3 fields) — 1 transaction + Outbox 1회 (multi-tx 회피)")
        void patchPreference_multipleFields_publishesOnce() {
            // Given
            NotificationPreference pref = NotificationPreference.createDefault(RECIPIENT_ID);
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.of(pref));
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(clock.instant()).willReturn(java.time.Instant.now());
            given(clock.getZone()).willReturn(java.time.ZoneOffset.UTC);

            // When — raid + chat + webPush 동시 변경
            service.patchPreference(RECIPIENT_ID,
                new NotificationPreferencePatchRequest(false, false, null, true));

            // Then — 3 필드 도메인 반영
            assertThat(pref.isRaidEventsEnabled()).isFalse();
            assertThat(pref.isChatEventsEnabled()).isFalse();
            assertThat(pref.isSystemEnabled()).isTrue();
            assertThat(pref.isWebPushEnabled()).isTrue();

            // Then — OutboxPublisher.publish 가 3회 아닌 1회만 호출
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Edge: preference 없을 때 기본값 생성 후 patch + OutboxPublisher 1회 호출")
        void patchPreference_noPref_createsDefaultAndPublishes() {
            // Given
            given(preferenceRepository.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
            given(preferenceRepository.save(any(NotificationPreference.class)))
                .willAnswer(inv -> inv.getArgument(0));
            given(uuidV7Generator.next()).willReturn(NOTIFICATION_ID);
            given(clock.instant()).willReturn(java.time.Instant.now());
            given(clock.getZone()).willReturn(java.time.ZoneOffset.UTC);

            // When
            service.patchPreference(RECIPIENT_ID,
                new NotificationPreferencePatchRequest(null, null, null, false));

            // Then — 기본값 preference 저장
            verify(preferenceRepository).save(any(NotificationPreference.class));

            // Then — OutboxPublisher.publish 정확히 1회
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: null userId 전달 시 NullPointerException")
        void patchPreference_nullUserId_throwsNullPointerException() {
            // When / Then
            assertThatThrownBy(() -> service.patchPreference(null,
                new NotificationPreferencePatchRequest(null, null, null, false)))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: null request 전달 시 NullPointerException")
        void patchPreference_nullRequest_throwsNullPointerException() {
            // When / Then
            assertThatThrownBy(() -> service.patchPreference(RECIPIENT_ID, null))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
