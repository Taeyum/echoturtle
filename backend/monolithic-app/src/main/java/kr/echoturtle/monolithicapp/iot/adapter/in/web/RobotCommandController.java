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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로봇 명령 발신 REST Controller (SUPER_ADMIN 전용).
 *
 * <p>인증: 글로벌 JWT 체인 ({@code common/security/SecurityConfig}) 이 JWT 디코드 → role 추출.
 * 클래스 레벨 {@link PreAuthorize} 가 SUPER_ADMIN role 만 통과시킨다.
 * 다른 어드민 컨트롤러 ({@code UserAdminController}, {@code NotificationAdminController}) 와 동일 패턴.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/robots")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class RobotCommandController {

    private final IssueRobotCommandUseCase issueRobotCommand;
    private final IssueManualControlUseCase issueManualControl;

    /**
     * 로봇 명령 발신.
     *
     * <pre>{@code
     * POST /api/v1/iot/robots/turtle_small_001/commands
     * Authorization: Bearer <SUPER_ADMIN JWT>
     * Origin:        https://echoturtle.kr
     * Content-Type:  application/json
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
     * Authorization: Bearer <SUPER_ADMIN JWT>
     * Origin:        https://echoturtle.kr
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
