package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.domain.CommandAck;

/**
 * 명령 확인 응답 저장 Port.
 *
 * <p>{@code command_id} 기준 idempotent 삽입을 보장한다.
 * 동일 명령에 대한 중복 ack 가 수신되어도 최초 1건만 저장된다.</p>
 *
 * @since 2026-05
 */
public interface RobotCommandAckRepository {

    /**
     * 명령 확인 응답을 저장하고 저장 성공 여부를 반환한다.
     *
     * <p>{@code command_id} 가 이미 존재하면 저장을 무시하고 {@code false} 를 반환한다 (dedup).
     * 최초 저장이 성공하면 {@code true} 를 반환한다.</p>
     *
     * @param commandAck 저장할 명령 확인 응답 도메인 객체
     * @return 최초 저장 성공 시 {@code true}, 중복으로 무시된 경우 {@code false}
     * @since 2026-05
     */
    boolean saveIfAbsent(CommandAck commandAck);
}
