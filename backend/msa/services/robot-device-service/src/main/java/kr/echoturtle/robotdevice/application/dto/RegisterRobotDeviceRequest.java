package kr.echoturtle.robotdevice.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 로봇 디바이스 등록 요청 레코드.
 *
 * @param robotCode    로봇 식별 코드 (예: TURTLE-001, 최대 40자)
 * @param serialNumber 하드웨어 시리얼 번호 (최대 64자)
 * @param name         로봇 표시명 (최대 80자)
 * @since 2026-05-10
 */
public record RegisterRobotDeviceRequest(
        @NotBlank
        @Size(max = 40)
        @Pattern(regexp = "^TURTLE-\\d{3}$", message = "TURTLE-NNN 형식이어야 합니다")
        String robotCode,

        @NotBlank
        @Size(max = 64)
        String serialNumber,

        @NotBlank
        @Size(max = 80)
        String name
) {}
