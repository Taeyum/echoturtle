package kr.echoturtle.notification.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link NotificationCommandService} dedup 및 preference update 통합 테스트.
 *
 * <p>실제 JPA + H2 + entity 의 {@code uniqueConstraints} 를 사용해
 * 동일 dedup key 의 재배달이 사전 {@code existsByEnvelopeIdAndRecipientIdAndNotificationType}
 * check 로 silent skip + {@code notification_dedup_skip_total} 메트릭이 증가하는지 검증한다.</p>
 *
 * <p>Outbox 발행 검증: {@link OutboxPublisher} 를 mock 으로 등록하여 preference update 메서드
 * 호출 시 {@code publish} 가 정확히 1회 호출되는지 확인한다.
 * 실제 Kafka relay 는 {@link kr.echoturtle.common.event.PollingOutboxRelay} 의 책임이므로
 * 여기서는 Outbox row INSERT 계약만 검증한다.</p>
 *
 * <p>본 테스트는 다음 회귀를 막는다.
 * <ul>
 *   <li>사전 existsBy check 가 빠지면 동일 dedup key 재배달 시 INSERT 가 시도되어
 *       JPA EntityManager 가 트랜잭션을 rollback-only 로 마킹한다.</li>
 *   <li>entity 의 {@code @Table(uniqueConstraints=...)} 가 빠지면 race window 의
 *       두 번째 INSERT 가 propagate 되지 않아 race 흡수가 동작하지 않는다.</li>
 *   <li>preference update 메서드 호출 시 {@link OutboxPublisher#publish} 가 누락되면
 *       notification-service 의 read-model 이 stale 상태로 남는다.</li>
 * </ul>
 * </p>
 *
 * <h3>왜 @DataJpaTest + H2 인가</h3>
 * <ul>
 *   <li>Hibernate ddl-auto=create-drop 이 entity {@code @Table(uniqueConstraints=...)} 로부터
 *       H2 에 동일한 unique index 를 생성한다. application 의 V003 Flyway 마이그레이션 (PostgreSQL 전용
 *       {@code gen_random_uuid()} 함수 의존) 대신 entity 메타데이터만으로 검증한다.</li>
 *   <li>H2 가 unique 제약 위반에 대해 PostgreSQL 과 동일한 {@code DataIntegrityViolationException}
 *       을 발생시키므로 race window 의 propagate 흐름까지 production 동작과 정합한 회귀 보장이 가능하다.</li>
 * </ul>
 *
 * @since 2026-05-15
 */
@DataJpaTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.default_schema=user_core",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:notif_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS user_core",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("NotificationCommandService dedup 통합 테스트 (@DataJpaTest + H2)")
class NotificationCommandServiceIntegrationTest {

    /**
     * 통합 테스트 전용 컨텍스트.
     *
     * <p>JPA Auditing, UuidV7Generator, MeterRegistry, NotificationCommandService 를
     * 실제 Spring proxy 로 등록한다.
     * {@code @DataJpaTest} slice 는 {@code @Service} 빈을 scan 하지 않으므로 명시적 등록이 필요하다.</p>
     *
     * <p>{@link OutboxPublisher} 는 {@code @MockBean} 으로 등록하여 {@code MANDATORY} 전파 전략에도
     * 트랜잭션 안에서 mock 이 호출되도록 한다.</p>
     */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
    @EntityScan(basePackages = "kr.echoturtle.notification.domain")
    @EnableJpaRepositories(basePackages = "kr.echoturtle.notification.infrastructure.persistence")
    static class IntegrationTestConfig {

        @Bean
        DateTimeProvider offsetDateTimeProvider() {
            return () -> Optional.of(OffsetDateTime.now(ZoneOffset.UTC));
        }

        @Bean
        UuidV7Generator uuidV7Generator() {
            return new UuidV7Generator();
        }

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        NotificationCommandService notificationCommandService(
                final NotificationRepository notificationRepository,
                final NotificationPreferenceRepository preferenceRepository,
                final UuidV7Generator uuidV7Generator,
                final MeterRegistry meterRegistry,
                final OutboxPublisher outboxPublisher,
                final Clock clock) {
            return new NotificationCommandService(
                    notificationRepository,
                    preferenceRepository,
                    uuidV7Generator,
                    meterRegistry,
                    outboxPublisher,
                    clock);
        }
    }

    @MockitoBean
    private OutboxPublisher outboxPublisher;

    @Autowired
    private NotificationCommandService service;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationPreferenceRepository preferenceRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    // =========================================================
    // Dedup 정상 동작
    // =========================================================

    @Nested
    @DisplayName("Dedup 정상 동작")
    class Dedup {

        @Test
        @DisplayName("Happy: 동일 (envelopeId, recipientId, type) 으로 두 번 produce 시 row 1개 + dedup_skip 1")
        void happy_sameDedupKey_secondCallSkipsAndIncrementsMetric() {
            // Given
            final UUID envelopeId = UUID.randomUUID();
            final UUID recipientId = UUID.randomUUID();

            // When — 동일 dedup key 로 fan-out 재배달 시뮬레이션
            service.produce(envelopeId, recipientId, NotificationType.RAID_COMPLETED,
                "레이드 완료", "참여하신 레이드가 완료되었습니다.", "/raids/1");
            service.produce(envelopeId, recipientId, NotificationType.RAID_COMPLETED,
                "레이드 완료", "참여하신 레이드가 완료되었습니다.", "/raids/1");

            // Then — DB row 1개만 존재
            assertThat(filteredCount(envelopeId, recipientId, NotificationType.RAID_COMPLETED))
                .isEqualTo(1);

            // Then — dedup_skip 메트릭이 type 태그와 함께 1 증가
            final Counter counter = meterRegistry.find("notification_dedup_skip_total")
                .tag("type", NotificationType.RAID_COMPLETED.name())
                .counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Happy: 다른 recipientId 로 동일 envelopeId+type 호출 시 row 2개 (fan-out)")
        void happy_differentRecipients_sameEnvelopeId_createsTwoRows() {
            // Given
            final UUID envelopeId = UUID.randomUUID();
            final UUID recipientA = UUID.randomUUID();
            final UUID recipientB = UUID.randomUUID();

            // When
            service.produce(envelopeId, recipientA, NotificationType.RAID_CANCELLED,
                "취소", "본문", null);
            service.produce(envelopeId, recipientB, NotificationType.RAID_CANCELLED,
                "취소", "본문", null);

            // Then — 동일 envelopeId 라도 recipient 가 다르면 별개 row
            assertThat(filteredCount(envelopeId, recipientA, NotificationType.RAID_CANCELLED))
                .isEqualTo(1);
            assertThat(filteredCount(envelopeId, recipientB, NotificationType.RAID_CANCELLED))
                .isEqualTo(1);
        }

        @Test
        @DisplayName("Happy: 다른 type 으로 동일 envelopeId+recipientId 호출 시 row 2개")
        void happy_differentTypes_sameEnvelopeAndRecipient_createsTwoRows() {
            // Given
            final UUID envelopeId = UUID.randomUUID();
            final UUID recipientId = UUID.randomUUID();

            // When
            service.produce(envelopeId, recipientId, NotificationType.RAID_COMPLETED,
                "완료", "본문", null);
            service.produce(envelopeId, recipientId, NotificationType.SYSTEM,
                "시스템", "본문", null);

            // Then
            assertThat(filteredCount(envelopeId, recipientId, NotificationType.RAID_COMPLETED))
                .isEqualTo(1);
            assertThat(filteredCount(envelopeId, recipientId, NotificationType.SYSTEM))
                .isEqualTo(1);
        }

        @Test
        @DisplayName("Negative: 동일 dedup key 로 세 번 호출 시 row 1개 + dedup_skip 2")
        void negative_threeCalls_sameKey_counterIsTwo() {
            // Given
            final UUID envelopeId = UUID.randomUUID();
            final UUID recipientId = UUID.randomUUID();

            // When
            service.produce(envelopeId, recipientId, NotificationType.PHOTO_CONFIRMED,
                "사진", "본문", null);
            service.produce(envelopeId, recipientId, NotificationType.PHOTO_CONFIRMED,
                "사진", "본문", null);
            service.produce(envelopeId, recipientId, NotificationType.PHOTO_CONFIRMED,
                "사진", "본문", null);

            // Then
            assertThat(filteredCount(envelopeId, recipientId, NotificationType.PHOTO_CONFIRMED))
                .isEqualTo(1);
            final Counter counter = meterRegistry.find("notification_dedup_skip_total")
                .tag("type", NotificationType.PHOTO_CONFIRMED.name())
                .counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(2.0);
        }
    }

    // =========================================================
    // patchPreference + Outbox 단일 발행 계약 (P1 — single tx + single event)
    // =========================================================

    @Nested
    @DisplayName("patchPreference — 단일 transaction + Outbox 단일 발행 계약")
    class PatchPreferenceOutbox {

        @Test
        @DisplayName("Happy: 단일 필드 patch (webPushEnabled) → preference 저장 + OutboxPublisher 1회 호출")
        void patchPreference_webPushOnly_savesAndPublishesOnce() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(null, null, null, false));

            // Then — DB 에 preference row 저장
            Optional<NotificationPreference> found = preferenceRepository.findByUserId(userId);
            assertThat(found).isPresent();
            assertThat(found.get().isWebPushEnabled()).isFalse();

            // Then — OutboxPublisher.publish 정확히 1회
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: 다중 필드 patch (4 fields) → 1 transaction + Outbox 1회 (multi-tx 회피)")
        void patchPreference_allFields_publishesOnce() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When — 모든 4 필드 동시 변경
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(false, false, false, false));

            // Then — DB snapshot 정합
            NotificationPreference saved = preferenceRepository.findByUserId(userId).orElseThrow();
            assertThat(saved.isRaidEventsEnabled()).isFalse();
            assertThat(saved.isChatEventsEnabled()).isFalse();
            assertThat(saved.isSystemEnabled()).isFalse();
            assertThat(saved.isWebPushEnabled()).isFalse();

            // Then — OutboxPublisher.publish 가 4회 아닌 1회만 호출
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: 부분 patch (raid 만 false) → 1 필드만 변경 + 나머지 기본값 유지")
        void patchPreference_partialField_onlyNonNullsApplied() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When — raid 만 false
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(false, null, null, null));

            // Then — raid 만 false, 나머지 true 유지
            NotificationPreference saved = preferenceRepository.findByUserId(userId).orElseThrow();
            assertThat(saved.isRaidEventsEnabled()).isFalse();
            assertThat(saved.isChatEventsEnabled()).isTrue();
            assertThat(saved.isSystemEnabled()).isTrue();
            assertThat(saved.isWebPushEnabled()).isTrue();
        }

        @Test
        @DisplayName("Edge: 기존 preference 없는 userId 에 patchPreference 호출 시 기본값 생성 후 webPushEnabled=false 저장")
        void patchPreference_noExistingPreference_createsDefaultThenApplies() {
            // Given
            final UUID userId = UUID.randomUUID();
            assertThat(preferenceRepository.findByUserId(userId)).isEmpty();

            // When
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(null, null, null, false));

            // Then
            NotificationPreference pref = preferenceRepository.findByUserId(userId).orElseThrow();
            assertThat(pref.isWebPushEnabled()).isFalse();
            assertThat(pref.isRaidEventsEnabled()).isTrue();
            assertThat(pref.isChatEventsEnabled()).isTrue();
            assertThat(pref.isSystemEnabled()).isTrue();
        }

        @Test
        @DisplayName("Edge: 모든 필드 null 인 patch — 도메인 변경 없이 현 snapshot Outbox 1회 발행")
        void patchPreference_allNull_publishesCurrentSnapshotOnce() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When — 모든 필드 null
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(null, null, null, null));

            // Then — preference 기본값으로 lazy 생성 (변경 없음)
            NotificationPreference pref = preferenceRepository.findByUserId(userId).orElseThrow();
            assertThat(pref.isRaidEventsEnabled()).isTrue();
            assertThat(pref.isChatEventsEnabled()).isTrue();
            assertThat(pref.isSystemEnabled()).isTrue();
            assertThat(pref.isWebPushEnabled()).isTrue();

            // Then — Outbox publish 1회 (현 snapshot 발행)
            verify(outboxPublisher, times(1)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Edge: 동일 patch 2회 호출 시 Outbox 2회 발행 (at-least-once)")
        void patchPreference_sameValueRetoggle_publishesTwice() {
            // Given
            final UUID userId = UUID.randomUUID();
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(null, null, null, true));

            // When — 같은 값으로 재호출
            service.patchPreference(userId,
                new NotificationPreferencePatchRequest(null, null, null, true));

            // Then — 각 호출마다 1회씩 총 2회 publish
            verify(outboxPublisher, times(2)).publish(
                anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: patchPreference null userId 전달 시 NullPointerException")
        void patchPreference_nullUserId_throwsNullPointerException() {
            // When / Then
            org.junit.jupiter.api.Assertions.assertThrows(
                NullPointerException.class,
                () -> service.patchPreference(null,
                    new NotificationPreferencePatchRequest(null, null, null, false)));
        }

        @Test
        @DisplayName("Negative: patchPreference null request 전달 시 NullPointerException")
        void patchPreference_nullRequest_throwsNullPointerException() {
            // When / Then
            org.junit.jupiter.api.Assertions.assertThrows(
                NullPointerException.class,
                () -> service.patchPreference(UUID.randomUUID(), null));
        }
    }

    private long filteredCount(final UUID envelopeId, final UUID recipientId, final NotificationType type) {
        return notificationRepository.findAll().stream()
            .filter(n -> n.getEnvelopeId().equals(envelopeId))
            .filter(n -> n.getRecipientId().equals(recipientId))
            .filter(n -> n.getNotificationType() == type)
            .count();
    }
}
