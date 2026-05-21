package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.jpa.replay;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashDetectionReplayPort.ReplayItem;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaEntity;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TrashDetectionReplayAdapter} PostgreSQL contract 통합 테스트.
 *
 * <p>derived query 가 raidId, id cursor, LOST 제외, id 오름차순, limit 100 계약을
 * 실제 PostgreSQL/Flyway schema 위에서 만족하는지 검증한다.</p>
 *
 * @since 2026-05
 */
@DisplayName("TrashDetectionReplayAdapter 통합 테스트")
class TrashDetectionReplayAdapterIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TrashDetectionReplayAdapter adapter;

    @Autowired
    private TrashDetectionJpaRepository repository;

    @AfterEach
    void tearDown() {
        this.repository.deleteAll();
    }

    @Test
    @DisplayName("raidId와 lastEventId 이후 row만 LOST 제외 후 id 오름차순으로 최대 100건 조회한다")
    void findAfter_filtersByRaidAndCursorAndStatus_thenOrdersByIdAsc() {
        final UUID raidId = UUID.randomUUID();
        final UUID otherRaidId = UUID.randomUUID();
        final UUID lastId = uuid("00000000-0000-0000-0000-000000000010");
        final UUID nextId1 = uuid("00000000-0000-0000-0000-000000000011");
        final UUID nextId2 = uuid("00000000-0000-0000-0000-000000000012");
        final UUID lostId = uuid("00000000-0000-0000-0000-000000000013");
        final UUID otherRaidNextId = uuid("00000000-0000-0000-0000-000000000014");

        this.repository.save(entity(lastId, raidId, "DETECTED", "trash-last"));
        this.repository.save(entity(nextId2, raidId, "TRACKED", "trash-next-2"));
        this.repository.save(entity(nextId1, raidId, "DETECTED", "trash-next-1"));
        this.repository.save(entity(lostId, raidId, "LOST", "trash-lost"));
        this.repository.save(entity(otherRaidNextId, otherRaidId, "DETECTED", "trash-other-raid"));

        final List<ReplayItem> result = this.adapter.findAfter(raidId, lastId.toString());

        assertThat(result)
                .extracting(ReplayItem::eventId)
                .containsExactly(nextId1.toString(), nextId2.toString());
        assertThat(result)
                .extracting(item -> item.payload().raidId())
                .containsOnly(raidId);
        assertThat(result)
                .extracting(item -> item.payload().detectionStatus())
                .doesNotContain("LOST");
    }

    @Test
    @DisplayName("replay 조회는 최대 100건만 반환한다")
    void findAfter_limitsResultTo100Rows() {
        final UUID raidId = UUID.randomUUID();
        final UUID lastId = uuid("00000000-0000-0000-0000-000000001000");
        final List<TrashDetectionJpaEntity> entities = new ArrayList<>();
        entities.add(entity(lastId, raidId, "DETECTED", "trash-limit-last"));
        for (int i = 1; i <= 101; i++) {
            final UUID id = uuid(String.format("00000000-0000-0000-0000-%012d", 1000 + i));
            entities.add(entity(id, raidId, "DETECTED", "trash-limit-" + i));
        }
        this.repository.saveAll(entities);

        final List<ReplayItem> result = this.adapter.findAfter(raidId, lastId.toString());

        assertThat(result).hasSize(100);
        assertThat(result.get(0).eventId())
                .isEqualTo(uuid("00000000-0000-0000-0000-000000001001").toString());
        assertThat(result.get(99).eventId())
                .isEqualTo(uuid("00000000-0000-0000-0000-000000001100").toString());
    }

    private static UUID uuid(final String value) {
        return UUID.fromString(value);
    }

    private static TrashDetectionJpaEntity entity(
            final UUID id,
            final UUID raidId,
            final String status,
            final String trashId
    ) {
        return TrashDetectionJpaEntity.builder()
                .id(id)
                .trashId(trashId)
                .deviceId("robot-01")
                .classId(1)
                .className("plastic")
                .positionFrameId("map")
                .positionX(0.0)
                .positionY(0.0)
                .positionZ(0.0)
                .confidence(BigDecimal.valueOf(0.900))
                .detectionStatus(status)
                .observedAt(OffsetDateTime.now().minusSeconds(1))
                .receivedAt(OffsetDateTime.now())
                .raidId(raidId)
                .build();
    }
}
