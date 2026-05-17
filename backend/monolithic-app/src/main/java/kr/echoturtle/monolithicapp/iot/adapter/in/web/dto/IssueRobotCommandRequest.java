package kr.echoturtle.monolithicapp.iot.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * `POST /api/v1/iot/robots/{robotId}/commands` 요청 본문.
 *
 * @param action     명세 11종 action 이름 (대문자 snake_case)
 * @param robotName  표시 이름 (옵션, envelope.robot_name 으로 흘러감)
 * @param data       action 별 추가 필드 (CLEAN_TRASH: trash_id/cleaning_method/position, SPEAK: text, EXPRESS: expression)
 * @param reason     호출자 메모 (옵션, 로깅용)
 * @since 2026-05
 */
public record IssueRobotCommandRequest(
        @NotBlank String action,
        @JsonProperty("robot_name") String robotName,
        Map<String, Object> data,
        String reason
) {
}
