package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.OutboxEntity;
import kr.echoturtle.common.event.OutboxRepository;
import kr.echoturtle.common.event.PollingOutboxRelay;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 레이드 라이프사이클 통합 테스트.
 *
 * <p>createCitizenRaid → activate → complete / requestCancellation 시나리오를 실행하고
 * Outbox 에 이벤트가 적재되는지, PollingOutboxRelay 폴링 후 Kafka 토픽에서
 * 메시지가 수신되는지, sentAt 이 갱신되는지를 검증한다.</p>
 *
 * <p>신규 표준 경로 서비스 메서드 ({@code activate}, {@code complete}, {@code requestCancellation}) 와
 * 에러코드 (ENG_017 / ENG_018 / ENG_019 / ENG_020) 검증을 포함한다.</p>
 *
 * <p>Kafka 수신 검증은 {@link Awaitility#await()} 로 최대 30초 조건 대기하여
 * race condition 없이 검증한다. {@code consumeFromKafka} 의 단일 poll 시간은
 * 500ms 로 짧게 유지하며 awaitility 가 반복 호출을 담당한다.</p>
 *
 * @since 2026-05-11
 */
@Tag("integration")
@DisplayName("RaidLifecycle 통합 테스트")
class RaidLifecycleIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private RaidService raidService;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private PollingOutboxRelay pollingOutboxRelay;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Test
    @DisplayName("레이드 생성 → 활성화 → 완료 후 Outbox 에 3개 이벤트가 적재된다")
    void raidLifecycle_createActivateComplete_outboxHas3Events() {
        // given
        final UUID creatorId = UUID.randomUUID();
        final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
        final OffsetDateTime endAt = scheduledAt.plusHours(2);
        final long beforeCount = this.outboxRepository.count();

        // when — 생성
        final Raid raid = this.raidService.createCitizenRaid(
                creatorId, "통합테스트 레이드", "설명", "서울",
                37.5, 127.0, 10, scheduledAt, endAt);

        // when — 활성화
        this.raidService.activateRaid(raid.getId(), creatorId);

        // when — 완료
        this.raidService.completeRaid(raid.getId(), creatorId);

        // then — Outbox 에 3개 이벤트 적재
        final long afterCount = this.outboxRepository.count();
        assertThat(afterCount - beforeCount).isEqualTo(3);

        final List<OutboxEntity> newEvents = this.outboxRepository
                .findAll()
                .stream()
                .filter(e -> e.getPublishedAt() == null)
                .filter(e -> e.getAggregateId().equals(raid.getId().toString()))
                .toList();
        assertThat(newEvents).hasSize(3);

        // topic 은 RAID_LIFECYCLE_V1, eventType(ce_type) 은 각 이벤트별 고유 값
        final List<String> topics = newEvents.stream()
                .map(OutboxEntity::getTopic)
                .toList();
        assertThat(topics).allMatch(t -> t.equals(TurtleTopics.RAID_LIFECYCLE_V1));

        final List<String> eventTypes = newEvents.stream()
                .map(OutboxEntity::getEventType)
                .toList();
        // ce_type 은 topic 과 달리 이벤트별로 고유해야 한다
        assertThat(eventTypes).containsExactlyInAnyOrder(
                "turtle.raid.created.v1", "turtle.raid.activated.v1", "turtle.raid.completed.v1");
    }

    @Test
    @DisplayName("OutboxRelay 폴링 후 Kafka 토픽에서 메시지를 수신하고 sentAt 이 갱신된다")
    void raidLifecycle_afterRelay_kafkaMessageReceivedAndOutboxMarked() {
        // given
        final UUID creatorId = UUID.randomUUID();
        final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
        final OffsetDateTime endAt = scheduledAt.plusHours(2);

        final Raid raid = this.raidService.createCitizenRaid(
                creatorId, "릴레이 검증 레이드", "설명", null,
                null, null, 5, scheduledAt, endAt);
        this.raidService.activateRaid(raid.getId(), creatorId);

        // when — relay 실행
        this.pollingOutboxRelay.relay();

        // then — Outbox published_at 갱신 확인
        final List<OutboxEntity> allEvents = this.outboxRepository.findAll();
        final boolean anyPublished = allEvents.stream()
                .filter(e -> e.getAggregateId().equals(raid.getId().toString()))
                .anyMatch(e -> e.getPublishedAt() != null);
        assertThat(anyPublished).isTrue();

        // then — Kafka 토픽에서 메시지 수신 확인 (awaitility: 최대 30초, poll 500ms)
        Awaitility.await()
                .atMost(30, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .until(() -> !consumeFromKafka(TurtleTopics.RAID_LIFECYCLE_V1, 500).isEmpty());
    }

    // ─── 신규 표준 경로 서비스 메서드 통합 테스트 ─────────────────────────────

    @Nested
    @DisplayName("신규 표준 경로 — activate/complete/requestCancellation")
    class NewLifecyclePathTests {

        @Test
        @DisplayName("activate 호출 — ACTIVE 상태 전이 + HostQrSessionResponse (qrToken, expiresAt) 반환")
        void activate_scheduledRaid_returnsHostQrSessionResponse() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "신규경로 활성화 테스트", "설명", null,
                    37.5, 127.0, 10, scheduledAt, endAt);

            // when
            final HostQrSessionResponse response = raidService.activate(raid.getId(), creatorId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.qrToken()).isNotBlank();
            assertThat(response.hostQrUrl()).contains(response.qrToken());
            assertThat(response.expiresAt()).isNotNull();
            assertThat(response.expiresAt()).isAfter(java.time.Instant.now());
        }

        @Test
        @DisplayName("activate 호출 후 Outbox 에 RaidActivated 이벤트가 적재된다")
        void activate_outboxHasRaidActivatedEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "활성화 Outbox 검증", "설명", null,
                    null, null, 5, scheduledAt, endAt);
            final long beforeCount = outboxRepository.count();

            // when
            raidService.activate(raid.getId(), creatorId);

            // then — activate 이벤트 1건 추가
            final long afterCount = outboxRepository.count();
            assertThat(afterCount - beforeCount).isEqualTo(1L);

            final List<OutboxEntity> events = outboxRepository.findAll().stream()
                    .filter(e -> e.getAggregateId().equals(raid.getId().toString()))
                    .filter(e -> e.getPublishedAt() == null)
                    .toList();
            assertThat(events).anyMatch(e -> e.getEventType().equals("turtle.raid.activated.v1"));
        }

        @Test
        @DisplayName("activate 이미 ACTIVE 상태 레이드 — HOST_QR_SESSION_CONFLICT(ENG_020) 예외")
        void activate_alreadyActiveQrSession_throwsConflict() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "QR 세션 충돌 테스트", "설명", null,
                    null, null, 5, scheduledAt, endAt);

            // when — 첫 번째 activate (QR 세션 생성)
            raidService.activate(raid.getId(), creatorId);

            // then — 두 번째 activate 는 ENG_020 충돌
            assertThatThrownBy(() -> raidService.activate(raid.getId(), creatorId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.HOST_QR_SESSION_CONFLICT));
        }

        @Test
        @DisplayName("complete 호출 — COMPLETED 상태 전이 + Outbox 이벤트 적재")
        void complete_activeRaid_completedStatusAndOutboxEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "완료 처리 테스트", "설명", null,
                    null, null, 5, scheduledAt, endAt);
            raidService.activate(raid.getId(), creatorId);
            final long beforeCount = outboxRepository.count();

            // when
            raidService.complete(raid.getId(), creatorId);

            // then
            final long afterCount = outboxRepository.count();
            assertThat(afterCount - beforeCount).isEqualTo(1L);

            final Raid completed = raidService.findById(raid.getId());
            assertThat(completed.getStatus()).isEqualTo(kr.echoturtle.engagement.domain.RaidStatus.COMPLETED);
        }

        @Test
        @DisplayName("complete — SCHEDULED 상태 레이드에 호출 시 INVALID_COMPLETION_REQUEST(ENG_019) 예외")
        void complete_scheduledRaid_throwsInvalidCompletionRequest() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusDays(1);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "완료불가 테스트", "설명", null,
                    null, null, 5, scheduledAt, endAt);

            // then
            assertThatThrownBy(() -> raidService.complete(raid.getId(), creatorId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.INVALID_COMPLETION_REQUEST));
        }

        @Test
        @DisplayName("requestCancellation 호출 — CANCELLED 상태 전이 + Outbox 이벤트 적재")
        void requestCancellation_scheduledRaid_cancelledStatusAndOutboxEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusDays(1);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "취소 요청 테스트", "설명", null,
                    null, null, 5, scheduledAt, endAt);
            final long beforeCount = outboxRepository.count();

            // when
            raidService.requestCancellation(raid.getId(), creatorId);

            // then
            final long afterCount = outboxRepository.count();
            assertThat(afterCount - beforeCount).isEqualTo(1L);

            final Raid cancelled = raidService.findById(raid.getId());
            assertThat(cancelled.getStatus()).isEqualTo(kr.echoturtle.engagement.domain.RaidStatus.CANCELLED);
        }

        @Test
        @DisplayName("requestCancellation — COMPLETED 상태 레이드에 호출 시 INVALID_CANCELLATION_REQUEST(ENG_018) 예외")
        void requestCancellation_completedRaid_throwsInvalidCancellationRequest() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);
            final Raid raid = raidService.createCitizenRaid(
                    creatorId, "취소불가 완료 레이드", "설명", null,
                    null, null, 5, scheduledAt, endAt);
            raidService.activate(raid.getId(), creatorId);
            raidService.complete(raid.getId(), creatorId);

            // then — COMPLETED 상태는 cancel() 호출 시 IllegalStateException → ENG_018
            assertThatThrownBy(() -> raidService.requestCancellation(raid.getId(), creatorId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isIn(EngagementErrorCode.INVALID_CANCELLATION_REQUEST,
                                    EngagementErrorCode.CANCELLATION_DEADLINE_PASSED));
        }
    }

    private List<ConsumerRecord<String, String>> consumeFromKafka(
            final String topic, final long pollTimeoutMs) {
        final Properties props = new Properties();
        props.put("bootstrap.servers", KAFKA.getBootstrapServers());
        props.put("group.id", "integration-test-consumer-" + UUID.randomUUID());
        props.put("auto.offset.reset", "earliest");
        props.put("key.deserializer", StringDeserializer.class.getName());
        props.put("value.deserializer", StringDeserializer.class.getName());

        final List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(topic));
            final ConsumerRecords<String, String> polled =
                    consumer.poll(Duration.ofMillis(pollTimeoutMs));
            polled.forEach(records::add);
        }
        return records;
    }
}
