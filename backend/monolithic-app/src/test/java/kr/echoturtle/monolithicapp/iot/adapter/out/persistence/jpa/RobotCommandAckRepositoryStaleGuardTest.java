package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandAckRepository;
import kr.echoturtle.monolithicapp.iot.domain.CommandAck;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RobotCommandAckRepositoryAdapter} dedup 단위 테스트.
 *
 * <p>{@code command_id} 기반 idempotent insert 가 올바르게 동작하는지 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotCommandAckRepositoryAdapter dedup")
class RobotCommandAckRepositoryStaleGuardTest {

    @Mock
    private RobotCommandAckJpaRepository jpaRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private RobotCommandAckRepositoryAdapter sut;

    private static final UUID FIXED_ID = UUID.fromString("01950000-0000-7000-8000-000000000001");
    private static final String COMMAND_ID = "00000000-0000-7000-8000-000000000099";
    private static final String DEVICE_ID = "robot-rt-001";

    private CommandAck buildAck(final String commandId, final String result) {
        return new CommandAck(
                commandId,
                DEVICE_ID,
                result,
                null,
                OffsetDateTime.now()
        );
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("신규 commandId 수신 시 insert 를 1회 호출한다")
        void save_newCommandId_callsInsertOnce() {
            // given
            when(uuidV7Generator.next()).thenReturn(FIXED_ID);
            when(jpaRepository.insertIgnoreDuplicate(
                    any(), any(), any(), any(), any(), any(), any(), any()
            )).thenReturn(1);

            // when
            sut.save(buildAck(COMMAND_ID, "ACK"));

            // then
            verify(jpaRepository, times(1)).insertIgnoreDuplicate(
                    eq(FIXED_ID),
                    eq(UUID.fromString(COMMAND_ID)),
                    eq(DEVICE_ID),
                    isNull(),
                    eq("ACK"),
                    isNull(),
                    any(OffsetDateTime.class),
                    any(OffsetDateTime.class)
            );
        }

        @Test
        @DisplayName("result 가 NACK 인 경우에도 정상 insert 를 호출한다")
        void save_nackResult_callsInsert() {
            // given
            when(uuidV7Generator.next()).thenReturn(FIXED_ID);
            when(jpaRepository.insertIgnoreDuplicate(
                    any(), any(), any(), any(), any(), any(), any(), any()
            )).thenReturn(1);

            // when
            sut.save(buildAck(COMMAND_ID, "NACK"));

            // then
            verify(jpaRepository, times(1)).insertIgnoreDuplicate(
                    any(), any(), any(), any(), eq("NACK"), any(), any(), any()
            );
        }
    }

    @Nested
    @DisplayName("Dedup — 중복 command_id")
    class DedupCase {

        @Test
        @DisplayName("중복 commandId 수신 시 insert 는 호출되지만 DB 에서 0 을 반환한다")
        void save_duplicateCommandId_insertReturnsZero() {
            // given
            when(uuidV7Generator.next()).thenReturn(FIXED_ID);
            when(jpaRepository.insertIgnoreDuplicate(
                    any(), any(), any(), any(), any(), any(), any(), any()
            )).thenReturn(0);

            // when
            sut.save(buildAck(COMMAND_ID, "ACK"));

            // then — insert 는 호출됐지만 반환값 0 (dedup)
            verify(jpaRepository, times(1)).insertIgnoreDuplicate(
                    any(), eq(UUID.fromString(COMMAND_ID)), any(), any(), any(), any(), any(), any()
            );
        }
    }

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        @Test
        @DisplayName("reason 이 null 이 아닌 경우 그대로 전달한다")
        void save_withReason_passesReasonToRepository() {
            // given
            when(uuidV7Generator.next()).thenReturn(FIXED_ID);
            final CommandAck ackWithReason = new CommandAck(
                    COMMAND_ID, DEVICE_ID, "TIMEOUT", "network timeout", OffsetDateTime.now());
            when(jpaRepository.insertIgnoreDuplicate(
                    any(), any(), any(), any(), any(), any(), any(), any()
            )).thenReturn(1);

            // when
            sut.save(ackWithReason);

            // then
            verify(jpaRepository, times(1)).insertIgnoreDuplicate(
                    any(), any(), any(), any(), eq("TIMEOUT"), eq("network timeout"), any(), any()
            );
        }
    }
}
