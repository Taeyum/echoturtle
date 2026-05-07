package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandAckRepository;
import kr.echoturtle.monolithicapp.iot.domain.CommandAck;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 명령 확인 응답 저장 Port 구현체 — JPA native query idempotent insert 를 통해 PostgreSQL 에 저장한다.
 *
 * <p>{@code ON CONFLICT (command_id) DO NOTHING} 으로 중복 ack 를 무시한다.</p>
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class RobotCommandAckRepositoryAdapter implements RobotCommandAckRepository {

    private final RobotCommandAckJpaRepository jpaRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 명령 확인 응답을 idempotent 삽입으로 저장한다.
     *
     * <p>동일 {@code commandId} 가 이미 존재하면 저장을 무시한다.</p>
     *
     * @param commandAck 저장할 명령 확인 응답 도메인 객체
     * @since 2026-05
     */
    @Override
    public void save(final CommandAck commandAck) {
        final UUID id = this.uuidV7Generator.next();
        final UUID commandId = UUID.fromString(commandAck.getCommandId());
        this.jpaRepository.insertIgnoreDuplicate(
                id,
                commandId,
                commandAck.getDeviceId(),
                null,
                commandAck.getResult(),
                commandAck.getReason(),
                commandAck.getObservedAt(),
                OffsetDateTime.now()
        );
    }
}
