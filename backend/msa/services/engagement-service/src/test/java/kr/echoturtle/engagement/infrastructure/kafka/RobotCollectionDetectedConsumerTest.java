package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.engagement.domain.TrashType;
import kr.echoturtle.engagement.infrastructure.persistence.RaidTrashSummaryProjectionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * RobotCollectionDetectedConsumer offset ack 순서 단위 테스트.
 *
 * @since 2026-05-13
 */
@DisplayName("RobotCollectionDetectedConsumer 단위 테스트")
class RobotCollectionDetectedConsumerTest {

    private static final String VALID_SOURCE = "/turtle/robot-collection-service";
    private static final String VALID_TYPE = "turtle.collection.recorded.v1";

    private final RaidTrashSummaryProjectionService projectionService =
            mock(RaidTrashSummaryProjectionService.class);
    private final RobotCollectionDetectedConsumer consumer = new RobotCollectionDetectedConsumer(
            new ObjectMapper(),
            this.projectionService
    );

    @Test
    @DisplayName("정상 이벤트는 projection service 호출이 반환된 뒤 ack 한다")
    void onCollectionRecorded_ackAfterProjectionServiceReturns() {
        final UUID raidId = UUID.randomUUID();
        final Acknowledgment acknowledgment = mock(Acknowledgment.class);

        this.consumer.onCollectionRecorded(
                buildPayload(raidId, "PLASTIC", 3),
                VALID_SOURCE,
                VALID_TYPE,
                acknowledgment
        );

        final InOrder order = inOrder(this.projectionService, acknowledgment);
        order.verify(this.projectionService).apply(raidId, TrashType.PLASTIC, 3);
        order.verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("projection service 실패 시 ack 하지 않고 실패 metric/log 기록 후 예외를 전파한다")
    void onCollectionRecorded_projectionFails_doesNotAck() {
        final UUID raidId = UUID.randomUUID();
        final Acknowledgment acknowledgment = mock(Acknowledgment.class);
        final RuntimeException failure = new RuntimeException("db commit failed");
        doThrow(failure)
                .when(this.projectionService)
                .apply(eq(raidId), eq(TrashType.METAL), eq(2));

        assertThatThrownBy(() -> this.consumer.onCollectionRecorded(
                buildPayload(raidId, "METAL", 2),
                VALID_SOURCE,
                VALID_TYPE,
                acknowledgment
        )).isSameAs(failure);

        verify(acknowledgment, never()).acknowledge();
        verify(this.projectionService).recordFailure(raidId, TrashType.METAL, 2, failure);
    }

    @Test
    @DisplayName("Kafka listener autoStartup 은 consumer enabled 플래그를 따른다")
    void kafkaListener_autoStartupUsesConsumerEnabledFlag() throws NoSuchMethodException {
        final Method method = RobotCollectionDetectedConsumer.class.getMethod(
                "onCollectionRecorded",
                String.class,
                String.class,
                String.class,
                Acknowledgment.class
        );

        final KafkaListener annotation = method.getAnnotation(KafkaListener.class);

        assertThat(annotation.autoStartup())
                .isEqualTo("${echoturtle.event.kafka.consumer.enabled:false}");
    }

    private String buildPayload(final UUID raidId, final String trashType, final int count) {
        return """
                {
                  "id": "%s",
                  "source": "%s",
                  "type": "%s",
                  "data": {
                    "raidId": "%s",
                    "trashType": "%s",
                    "count": %d
                  }
                }
                """.formatted(UUID.randomUUID(), VALID_SOURCE, VALID_TYPE, raidId, trashType, count);
    }
}
