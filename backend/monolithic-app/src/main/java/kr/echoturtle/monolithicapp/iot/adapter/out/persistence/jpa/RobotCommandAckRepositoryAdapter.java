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
 * <p>{@code ON CONFLICT (command_id) DO NOTHING} 으로 중복 ack 를 무시하고
 * 삽입 행 수({@code 0} 또는 {@code 1}) 를 {@code boolean} 으로 변환하여 반환한다.</p>
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class RobotCommandAckRepositoryAdapter implements RobotCommandAckRepository {

    private final RobotCommandAckJpaRepository jpaRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 명령 확인 응답을 idempotent 삽입으로 저장하고 최초 저장 여부를 반환한다.
     *
     * <p>동일 {@code commandId} 가 이미 존재하면 삽입을 생략하고 {@code false} 를 반환한다.
     * 삽입 행 수가 1 이면 {@code true}, 0 이면 {@code false} 다.</p>
     *
     * @param commandAck 저장할 명령 확인 응답 도메인 객체
     * @return 최초 저장 성공 시 {@code true}, 중복으로 무시된 경우 {@code false}
     * @since 2026-05
     */
    @Override
    public boolean saveIfAbsent(final CommandAck commandAck) {
        final UUID id = this.uuidV7Generator.next();
        final UUID commandId = UUID.fromString(commandAck.getCommandId());
        final int inserted = this.jpaRepository.insertIgnoreDuplicate(
                id,
                commandId,
                commandAck.getDeviceId(),
                null,
                commandAck.getResult(),
                commandAck.getReason(),
                commandAck.getObservedAt(),
                OffsetDateTime.now()
        );
        return inserted == 1;
    }
}
