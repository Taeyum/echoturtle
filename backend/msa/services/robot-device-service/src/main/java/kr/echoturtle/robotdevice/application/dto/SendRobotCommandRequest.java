package kr.echoturtle.robotdevice.application.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import kr.echoturtle.common.event.iot.RobotCommandAction;

/**
 * 관리자 로봇 명령 발행 요청 DTO.
 *
 * <p>{@code command} 필드는 {@link RobotCommandAction} 에 정의된 9종 명령 유형 이름이어야 한다.
 * 알 수 없는 명령 유형은 서비스 레이어에서 400 으로 거부한다.</p>
 *
 * @param command    명령 유형 (예: START_PATROL, STOP, EMERGENCY_STOP, EXPRESS)
 * @param params     명령별 추가 파라미터 맵 (nullable — 파라미터 없는 명령은 null 또는 빈 맵)
 * @since 2026-05-18
 */
public record SendRobotCommandRequest(

        @NotBlank(message = "command 는 필수입니다")
        String command,

        Map<String, Object> params
) {}
