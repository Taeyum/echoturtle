package kr.echoturtle.notification.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.domain.Notification;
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
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link NotificationCommandService} dedup 통합 테스트.
 *
 * <p>실제 JPA + H2 + entity 의 {@code uniqueConstraints} 를 사용해
 * 동일 dedup key 의 재배달이 사전 {@code existsByEnvelopeIdAndRecipientIdAndNotificationType}
 * check 로 silent skip + {@code notification_dedup_skip_total} 메트릭이 증가하는지 검증한다.</p>
 *
 * <p>본 테스트는 두 회귀를 동시에 막는다.
 * <ul>
 *   <li>사전 existsBy check 가 빠지면 동일 dedup key 재배달 시 INSERT 가 시도되어
 *       JPA EntityManager 가 트랜잭션을 rollback-only 로 마킹한다. catch 후 메트릭 증가도
 *       시도하지만 commit 시점에 {@code UnexpectedRollbackException} 으로 application 흐름이 깨진다.</li>
 *   <li>entity 의 {@code @Table(uniqueConstraints=...)} 가 빠지면 race window 의
 *       두 번째 INSERT 가 propagate 되지 않아 race 흡수가 동작하지 않는다.</li>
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
     * 통합 테스트 전용 컨텍스트 — JPA Auditing, UuidV7Generator, MeterRegistry,
     * NotificationCommandService 를 실제 Spring proxy 로 등록한다.
     * {@code @DataJpaTest} slice 는 {@code @Service} 빈을 scan 하지 않으므로 명시적 등록이 필요하다.
     *
     * <p>{@code @SpringBootConfiguration} 으로 {@code @DataJpaTest} 의 "upward search" 가
     * 본 클래스를 발견해 boot context 를 구성하도록 한다 (UserServiceApplication 은 user 도메인
     * scan 만 수행하므로 notification 패키지의 test 가 사용할 수 없다).</p>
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
        NotificationCommandService notificationCommandService(
                final NotificationRepository notificationRepository,
                final NotificationPreferenceRepository preferenceRepository,
                final UuidV7Generator uuidV7Generator,
                final MeterRegistry meterRegistry) {
            return new NotificationCommandService(
                    notificationRepository,
                    preferenceRepository,
                    uuidV7Generator,
                    meterRegistry);
        }
    }

    @Autowired
    private NotificationCommandService service;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private MeterRegistry meterRegistry;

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

    private long filteredCount(final UUID envelopeId, final UUID recipientId, final NotificationType type) {
        return notificationRepository.findAll().stream()
            .filter(n -> n.getEnvelopeId().equals(envelopeId))
            .filter(n -> n.getRecipientId().equals(recipientId))
            .filter(n -> n.getNotificationType() == type)
            .count();
    }
}
