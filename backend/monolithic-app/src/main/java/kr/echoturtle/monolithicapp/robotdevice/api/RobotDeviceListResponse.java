package kr.echoturtle.monolithicapp.robotdevice.api;

import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceResponse;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 로봇 디바이스 목록 응답 wrapper 레코드.
 *
 * <p>외부 API 응답을 wrapper로 감싸 {@code generatedAt} 메타데이터 노출 가능성을 확보한다.</p>
 *
 * @param robots      활성 로봇 디바이스 응답 목록
 * @param generatedAt 응답 생성 시각
 * @since 2026-04-26
 */
public record RobotDeviceListResponse(
        List<RobotDeviceResponse> robots,
        OffsetDateTime generatedAt
) {
}
