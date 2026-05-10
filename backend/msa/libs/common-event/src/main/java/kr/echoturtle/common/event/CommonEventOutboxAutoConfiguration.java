package kr.echoturtle.common.event;

import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Outbox 패턴 auto-configuration.
 *
 * <p>{@code echoturtle.event.outbox.enabled=true} 프로퍼티를 명시하고,
 * {@link KafkaTemplate} 빈이 존재하는 서비스에서만 Outbox 관련 빈을 등록한다.
 * {@link CommonEventKafkaProducerAutoConfiguration} 이후에 적용된다.</p>
 *
 * <p>활성화 조건 요약:
 * <ol>
 *   <li>{@code echoturtle.event.outbox.enabled=true}</li>
 *   <li>{@link KafkaTemplate} 빈이 컨텍스트에 존재 ({@code echoturtle.event.kafka.producer.enabled=true} 또는 자체 정의)</li>
 *   <li>{@link OutboxRepository} 빈이 존재 (JPA + {@code outbox_events} 테이블 schema)</li>
 * </ol>
 * </p>
 *
 * <p>본 auto-config 는 {@link Clock} 빈이 없으면 {@link Clock#systemUTC()} fallback 을 등록한다.
 * common-infra 의 ClockConfig 또는 common-web 의 commonWebSystemClock 이 이미 등록한 Clock 이 있으면
 * 그것을 우선 사용한다 ({@code @ConditionalOnMissingBean}).</p>
 *
 * <p><b>JPA scan 보장</b>: {@code @EntityScan} / {@code @EnableJpaRepositories} 로
 * {@link OutboxEntity} 와 {@link OutboxRepository} 를 서비스의 기본 component scan 위치와
 * 무관하게 명시 등록한다.</p>
 *
 * <p><b>주의</b>: 서비스가 자체 {@code @EnableJpaRepositories} 를 선언하면 본 설정과 충돌 가능.
 * 그 경우 서비스의 {@code basePackages} 에 {@code "kr.echoturtle.common.event"} 를 명시 추가 필요.</p>
 *
 * <p>서비스의 {@code application.yml} 에서 다음과 같이 활성화한다.
 * <pre>{@code
 * echoturtle:
 *   event:
 *     kafka:
 *       producer:
 *         enabled: true
 *     outbox:
 *       enabled: true
 *       fixed-delay: 5000   # 폴링 주기(ms), 기본 5000
 * }</pre>
 * </p>
 *
 * <p><b>사전 조건</b>: 본 auto-configuration 을 사용하는 서비스는 다음을 충족해야 한다.
 * <ul>
 *   <li>서비스의 Flyway migration 으로 {@code outbox_events} 테이블 schema 를 적용</li>
 *   <li>ShedLock {@link net.javacrumbs.shedlock.core.LockProvider} 빈 등록 — 미등록 시
 *       {@link PollingOutboxRelay}의 {@code @SchedulerLock} 이 동작하지 않아 multi-pod 중복 발행 방어가 무효화됨</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@AutoConfigureAfter(CommonEventKafkaProducerAutoConfiguration.class)
@ConditionalOnBean(KafkaTemplate.class)
@ConditionalOnProperty(
        prefix = "echoturtle.event.outbox",
        name = "enabled",
        havingValue = "true"
)
@EntityScan(basePackageClasses = OutboxEntity.class)
@EnableJpaRepositories(basePackageClasses = OutboxRepository.class)
public class CommonEventOutboxAutoConfiguration {

    /**
     * common-infra ClockConfig 또는 common-web fallback 이 없는 서비스를 위해
     * {@link Clock#systemUTC()} 를 fallback 으로 등록한다.
     *
     * <p>컨텍스트에 이미 {@link Clock} 빈이 존재하면 이 빈은 등록되지 않는다.</p>
     *
     * @return UTC 기준 시스템 {@link Clock}
     */
    @Bean
    @ConditionalOnMissingBean
    public Clock commonEventSystemClock() {
        return Clock.systemUTC();
    }

    /**
     * 미발행 Outbox 레코드를 조회하는 컴포넌트를 등록한다.
     *
     * @param repo Outbox JPA 리포지토리
     * @return {@link OutboxReader} 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboxReader outboxReader(OutboxRepository repo) {
        return new OutboxReader(repo);
    }

    /**
     * Outbox 발행 완료를 기록하는 컴포넌트를 등록한다.
     *
     * @param repo  Outbox JPA 리포지토리
     * @param clock 발행 완료 시각 결정용 {@link Clock}
     * @return {@link OutboxPublishedMarker} 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboxPublishedMarker outboxPublishedMarker(OutboxRepository repo, Clock clock) {
        return new OutboxPublishedMarker(repo, clock);
    }

    /**
     * Outbox 레코드를 저장하는 발행자를 등록한다.
     *
     * @param repo         Outbox JPA 리포지토리
     * @param objectMapper JSON 직렬화용 {@link com.fasterxml.jackson.databind.ObjectMapper}
     * @param clock        {@code createdAt} 시각 결정용 {@link Clock}
     * @return {@link OutboxPublisher} 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboxPublisher outboxPublisher(OutboxRepository repo,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper, Clock clock) {
        return new OutboxPublisher(repo, objectMapper, clock);
    }

    /**
     * Outbox 폴링 릴레이를 등록한다.
     *
     * <p>{@link net.javacrumbs.shedlock.core.LockProvider} 빈이 컨텍스트에 없으면
     * {@code @SchedulerLock} 이 동작하지 않아 multi-pod 환경에서 중복 발행 방어가 무효화된다.</p>
     *
     * @param reader         미발행 레코드 조회 컴포넌트
     * @param marker         발행 완료 기록 컴포넌트
     * @param kafkaTemplate  Kafka 발행 템플릿
     * @param objectMapper   CloudEvents envelope payload parse 용 (ce_id/ce_source header 추출)
     * @return {@link PollingOutboxRelay} 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    public PollingOutboxRelay pollingOutboxRelay(
            OutboxReader reader,
            OutboxPublishedMarker marker,
            KafkaTemplate<String, String> kafkaTemplate,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        return new PollingOutboxRelay(reader, marker, kafkaTemplate, objectMapper);
    }
}
