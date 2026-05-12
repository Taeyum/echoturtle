package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * {@link TrashDetectionStreamQueryAdapter} 단위 테스트.
 *
 * @since 2026-05
 */
@DisplayName("TrashDetectionStreamQueryAdapter 단위 테스트")
class TrashDetectionStreamQueryAdapterTest {

    private final TrashDetectionJpaRepository repository = mock(TrashDetectionJpaRepository.class);
    private final TrashDetectionStreamQueryAdapter adapter = new TrashDetectionStreamQueryAdapter(this.repository);

    @Test
    @DisplayName("relay 대상 row를 TrashDetectionStreamPayload로 변환한다")
    void findByDetectionId_candidateExists_returnsPayload() {
        final UUID detectionId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(1);
        final OffsetDateTime receivedAt = OffsetDateTime.now();
        given(this.repository.findStreamPayloadCandidateById(detectionId))
                .willReturn(Optional.of(entity(detectionId, raidId, observedAt, receivedAt)));

        final Optional<TrashDetectionStreamPayload> result = this.adapter.findByDetectionId(detectionId);

        assertThat(result).isPresent();
        assertThat(result.get().raidId()).isEqualTo(raidId);
        assertThat(result.get().detectionId()).isEqualTo(detectionId);
        assertThat(result.get().classId()).isEqualTo(1);
        assertThat(result.get().className()).isEqualTo("plastic");
        assertThat(result.get().confidence()).isEqualTo(0.912);
        assertThat(result.get().detectionStatus()).isEqualTo("DETECTED");
        assertThat(result.get().observedAt()).isEqualTo(observedAt);
        assertThat(result.get().receivedAt()).isEqualTo(receivedAt);
    }

    @Test
    @DisplayName("relay 대상 row가 없으면 empty를 반환한다")
    void findByDetectionId_candidateMissing_returnsEmpty() {
        final UUID detectionId = UUID.randomUUID();
        given(this.repository.findStreamPayloadCandidateById(detectionId)).willReturn(Optional.empty());

        final Optional<TrashDetectionStreamPayload> result = this.adapter.findByDetectionId(detectionId);

        assertThat(result).isEmpty();
    }

    private TrashDetectionJpaEntity entity(
            final UUID detectionId,
            final UUID raidId,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt
    ) {
        return TrashDetectionJpaEntity.builder()
                .id(detectionId)
                .trashId("trash-1")
                .deviceId("robot-1")
                .classId(1)
                .className("plastic")
                .positionFrameId("map")
                .positionX(1.0)
                .positionY(2.0)
                .positionZ(3.0)
                .confidence(BigDecimal.valueOf(0.912))
                .detectionStatus("DETECTED")
                .observedAt(observedAt)
                .receivedAt(receivedAt)
                .raidId(raidId)
                .build();
    }
}
