package kr.echoturtle.monolithicapp.iot.adapter.in.web;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.iot.adapter.in.web.dto.IssueManualControlRequest;
import kr.echoturtle.monolithicapp.iot.adapter.in.web.dto.IssueRobotCommandRequest;
import kr.echoturtle.monolithicapp.iot.adapter.in.web.dto.IssueRobotCommandResponse;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueManualControlUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueManualControlUseCase.IssueManualControlCommand;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueManualControlUseCase.IssueManualControlResult;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase.IssueRobotCommandCommand;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase.IssueRobotCommandResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로봇 명령 발신 REST Controller (운영자 / 관리자 전용).
 *
 * <p>인증: {@link kr.echoturtle.monolithicapp.iot.config.AdminApiKeyAuthFilter} 가
 * {@code X-Admin-API-Key} 헤더로 검증. JWT 와 무관.</p>
 *
 * <p>경로 prefix {@code /api/v1/iot/robots} — Spring Security 체인이
 * {@code /api/v1/iot/robots/**} 패턴으로 분리되어 별도 보안 정책 적용.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/robots")
@RequiredArgsConstructor
public class RobotCommandController {

    private final IssueRobotCommandUseCase issueRobotCommand;
    private final IssueManualControlUseCase issueManualControl;

    /**
     * 로봇 명령 발신.
     *
     * <pre>{@code
     * POST /api/v1/iot/robots/turtle_small_001/commands
     * X-Admin-API-Key: <ADMIN_API_KEY>
     * Origin:          https://echoturtle.kr
     * Content-Type:    application/json
     *
     * {"action":"CLEAN_TRASH","data":{"trash_id":"trash_0001","cleaning_method":"SUCTION","position":{"x":1.8,"y":3.9,"z":0}}}
     * }</pre>
     *
     * @param robotId 대상 로봇 식별자 (path)
     * @param request action + data + 옵션 메타
     * @return command_id + message_id + dispatched_at
     * @since 2026-05
     */
    @PostMapping("/{robotId}/commands")
    public ResponseEntity<IssueRobotCommandResponse> issueCommand(
            @PathVariable final String robotId,
            @Valid @RequestBody final IssueRobotCommandRequest request
    ) {
        final IssueRobotCommandResult result = this.issueRobotCommand.issue(
                new IssueRobotCommandCommand(
                        robotId,
                        request.robotName(),
                        request.action(),
                        request.data(),
                        request.reason()
                )
        );

        log.info("iot.command.dispatched robotId={} action={} commandId={}",
                robotId, request.action(), result.commandId());

        return ResponseEntity.ok(new IssueRobotCommandResponse(
                result.commandId(), result.messageId(), result.dispatchedAt()));
    }

    /**
     * 수동 조종 입력 발신.
     *
     * <pre>{@code
     * POST /api/v1/iot/robots/turtle_small_001/manual-control
     * X-Admin-API-Key: <ADMIN_API_KEY>
     * Origin:          https://echoturtle.kr
     *
     * {"linear_x": 0.5, "angular_z": 0.1}
     * }</pre>
     *
     * @param robotId 대상 로봇 식별자 (path)
     * @param request 조이스틱 입력
     * @return command_id + message_id + dispatched_at
     * @since 2026-05
     */
    @PostMapping("/{robotId}/manual-control")
    public ResponseEntity<IssueRobotCommandResponse> issueManualControl(
            @PathVariable final String robotId,
            @Valid @RequestBody final IssueManualControlRequest request
    ) {
        final IssueManualControlResult result = this.issueManualControl.issue(
                new IssueManualControlCommand(
                        robotId,
                        request.linearX(),
                        request.angularZ()
                )
        );

        return ResponseEntity.ok(new IssueRobotCommandResponse(
                result.commandId(), result.messageId(), result.dispatchedAt()));
    }
}
