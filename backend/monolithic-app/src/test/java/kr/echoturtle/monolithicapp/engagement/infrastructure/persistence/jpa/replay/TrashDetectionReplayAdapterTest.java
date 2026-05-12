package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.jpa.replay;

import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashDetectionReplayPort.ReplayItem;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaEntity;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link TrashDetectionReplayAdapter} 단위 테스트.
 *
 * <p>{@link TrashDetectionJpaRepository}를 Mock으로 대체하여
 * findAfter 계약과 매핑 로직을 검증한다.
 * Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TrashDetectionReplayAdapter 단위 테스트")
class TrashDetectionReplayAdapterTest {

    @Mock
    private TrashDetectionJpaRepository repository;

    @Mock
    private SseMetrics sseMetrics;

    @InjectMocks
    private TrashDetectionReplayAdapter adapter;

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 replay 조회")
    class HappyPath {

        @Test
        @DisplayName("유효한 raidId와 lastEventId 로 조회 시 ReplayItem 목록을 반환한다")
        void findAfter_validInput_returnsReplayItems() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastDetectionId = UUID.randomUUID();
            final UUID nextId = UUID.randomUUID();
            final TrashDetectionJpaEntity entity = buildEntity(nextId, raidId, "DETECTED");
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    eq(raidId), eq(lastDetectionId), eq("LOST")))
                    .willReturn(List.of(entity));

            // when
            final List<ReplayItem> result = adapter.findAfter(raidId, lastDetectionId.toString());

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).eventId()).isEqualTo(nextId.toString());
            assertThat(result.get(0).payload().raidId()).isEqualTo(raidId);
            assertThat(result.get(0).payload().detectionId()).isEqualTo(nextId);
            verify(sseMetrics).incrementReplayCalls(true);
        }

        @Test
        @DisplayName("N건 row 반환 시 N개의 ReplayItem을 id 오름차순으로 반환한다")
        void findAfter_multipleRows_returnsAllItemsInOrder() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastId = UUID.randomUUID();
            final UUID id1 = UUID.randomUUID();
            final UUID id2 = UUID.randomUUID();
            final UUID id3 = UUID.randomUUID();
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any()))
                    .willReturn(List.of(
                            buildEntity(id1, raidId, "DETECTED"),
                            buildEntity(id2, raidId, "PROCESSING"),
                            buildEntity(id3, raidId, "COLLECTED")
                    ));

            // when
            final List<ReplayItem> result = adapter.findAfter(raidId, lastId.toString());

            // then
            assertThat(result).hasSize(3);
            assertThat(result.get(0).eventId()).isEqualTo(id1.toString());
            assertThat(result.get(1).eventId()).isEqualTo(id2.toString());
            assertThat(result.get(2).eventId()).isEqualTo(id3.toString());
        }

        @Test
        @DisplayName("payload 필드가 entity 값과 정확히 매핑된다")
        void findAfter_entityMapping_allFieldsCorrect() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastId = UUID.randomUUID();
            final UUID entityId = UUID.randomUUID();
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(2);
            final OffsetDateTime receivedAt = OffsetDateTime.now();
            final TrashDetectionJpaEntity entity = TrashDetectionJpaEntity.builder()
                    .id(entityId)
                    .trashId("trash-x")
                    .deviceId("robot-01")
                    .classId(3)
                    .className("bottle")
                    .positionFrameId("map")
                    .positionX(1.0)
                    .positionY(2.0)
                    .positionZ(0.0)
                    .confidence(BigDecimal.valueOf(0.875))
                    .detectionStatus("DETECTED")
                    .observedAt(observedAt)
                    .receivedAt(receivedAt)
                    .raidId(raidId)
                    .build();
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any()))
                    .willReturn(List.of(entity));

            // when
            final List<ReplayItem> result = adapter.findAfter(raidId, lastId.toString());

            // then
            assertThat(result).hasSize(1);
            final var payload = result.get(0).payload();
            assertThat(payload.raidId()).isEqualTo(raidId);
            assertThat(payload.detectionId()).isEqualTo(entityId);
            assertThat(payload.classId()).isEqualTo(3);
            assertThat(payload.className()).isEqualTo("bottle");
            assertThat(payload.confidence()).isEqualTo(0.875);
            assertThat(payload.detectionStatus()).isEqualTo("DETECTED");
            assertThat(payload.observedAt()).isEqualTo(observedAt);
            assertThat(payload.receivedAt()).isEqualTo(receivedAt);
        }

        @Test
        @DisplayName("repository 조회 결과가 빈 목록이면 빈 목록을 반환한다")
        void findAfter_emptyRepositoryResult_returnsEmptyList() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastId = UUID.randomUUID();
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any()))
                    .willReturn(List.of());

            // when
            final List<ReplayItem> result = adapter.findAfter(raidId, lastId.toString());

            // then
            assertThat(result).isEmpty();
            verify(sseMetrics).incrementReplayCalls(false);
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("lastEventId 가 null 이면 repository 호출 없이 빈 목록을 반환한다")
        void findAfter_nullLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), null);

            // then
            assertThat(result).isEmpty();
            verify(sseMetrics).incrementReplayCalls(false);
            verify(repository, never()).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any());
        }

        @Test
        @DisplayName("lastEventId 가 blank 이면 repository 호출 없이 빈 목록을 반환한다")
        void findAfter_blankLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), "   ");

            // then
            assertThat(result).isEmpty();
            verify(repository, never()).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any());
        }

        @Test
        @DisplayName("lastEventId 가 UUID 형식이 아니면 repository 호출 없이 빈 목록을 반환한다")
        void findAfter_invalidUuidLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), "not-a-uuid");

            // then
            assertThat(result).isEmpty();
            verify(repository, never()).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any());
        }

        @Test
        @DisplayName("raidId 가 null 이면 repository 호출 없이 빈 목록을 반환한다")
        void findAfter_nullRaidId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(null, UUID.randomUUID().toString());

            // then
            assertThat(result).isEmpty();
            verify(repository, never()).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), any());
        }

        @Test
        @DisplayName("다른 raidId 의 row 는 반환되지 않는다 — repository 에 올바른 raidId 가 전달된다")
        void findAfter_correctRaidIdPassedToRepository() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastId = UUID.randomUUID();
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    eq(raidId), eq(lastId), eq("LOST")))
                    .willReturn(List.of());

            // when
            adapter.findAfter(raidId, lastId.toString());

            // then
            verify(repository).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    eq(raidId), eq(lastId), eq("LOST"));
        }

        @Test
        @DisplayName("repository 에 excludedStatus 로 LOST 가 전달된다")
        void findAfter_excludedStatusIsLost() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID lastId = UUID.randomUUID();
            given(repository.findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), eq("LOST")))
                    .willReturn(List.of());

            // when
            adapter.findAfter(raidId, lastId.toString());

            // then
            verify(repository).findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                    any(), any(), eq("LOST"));
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로 및 잘못된 입력")
    class NegativeTest {

        @Test
        @DisplayName("lastEventId 에 공백 문자열이 오면 예외 없이 빈 목록을 반환한다")
        void findAfter_emptyStringLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), "");

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("lastEventId 에 숫자만 있는 잘못된 UUID 형식이 오면 예외 없이 빈 목록을 반환한다")
        void findAfter_numericOnlyLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), "12345");

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("lastEventId 에 부분 UUID 형식이 오면 예외 없이 빈 목록을 반환한다")
        void findAfter_partialUuidLastEventId_returnsEmpty() {
            // when
            final List<ReplayItem> result = adapter.findAfter(UUID.randomUUID(), "550e8400-e29b");

            // then
            assertThat(result).isEmpty();
        }
    }

    // =========================================================================
    // Test Fixture
    // =========================================================================

    private TrashDetectionJpaEntity buildEntity(
            final UUID id,
            final UUID raidId,
            final String detectionStatus
    ) {
        return TrashDetectionJpaEntity.builder()
                .id(id)
                .trashId("trash-" + id)
                .deviceId("robot-01")
                .classId(1)
                .className("plastic")
                .positionFrameId("map")
                .positionX(0.0)
                .positionY(0.0)
                .positionZ(0.0)
                .confidence(BigDecimal.valueOf(0.9))
                .detectionStatus(detectionStatus)
                .observedAt(OffsetDateTime.now().minusSeconds(1))
                .receivedAt(OffsetDateTime.now())
                .raidId(raidId)
                .build();
    }
}
