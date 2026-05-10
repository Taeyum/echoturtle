package kr.echoturtle.robotdevice.application.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 로봇 디바이스 목록 응답 wrapper 레코드.
 *
 * <p>외부 API 응답을 wrapper로 감싸 {@code generatedAt} 메타데이터를 노출한다.</p>
 * <p>monolithic-app의 {@code RobotDeviceListResponse} 와 1:1 호환한다.</p>
 *
 * @param robots      로봇 디바이스 응답 목록
 * @param generatedAt 응답 생성 시각
 * @since 2026-05-10
 */
public record RobotDeviceListResponse(
        List<RobotDeviceResponse> robots,
        OffsetDateTime generatedAt
) {}
