package kr.echoturtle.robotdevice.application.dto;

import jakarta.validation.constraints.NotNull;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;

/**
 * 로봇 디바이스 상태 변경 요청 레코드.
 *
 * @param status 변경할 운영 상태
 * @since 2026-05-10
 */
public record ChangeStatusRequest(
        @NotNull
        RobotDeviceStatus status
) {}
