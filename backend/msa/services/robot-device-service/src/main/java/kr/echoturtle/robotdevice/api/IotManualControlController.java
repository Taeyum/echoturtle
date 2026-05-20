package kr.echoturtle.robotdevice.api;

import jakarta.validation.Valid;
import kr.echoturtle.robotdevice.application.IssueManualControlService;
import kr.echoturtle.robotdevice.application.dto.IssueManualControlRequest;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandResponse;
import kr.echoturtle.robotdevice.application.port.in.IssueManualControlUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * IoT 수동 제어 명령 REST 컨트롤러.
 *
 * <p>조이스틱 입력(linear_x, angular_z)을 받아 Kafka Outbox 를 통해
 * MQTT {@code eco-turtle/robots/{robotId}/manual-control} 로 relay 한다.
 * ROLE_ADMIN 또는 ROLE_SUPER_ADMIN 권한을 가진 사용자만 호출할 수 있다.</p>
 *
 * @since 2026-05-19
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/iot/robots")
public class IotManualControlController {

    private final IssueManualControlService manualControlService;

    /**
     * 지정한 로봇에 수동 제어 명령을 발행한다.
     *
     * <p>속도 값 범위([−1.0, 1.0]) 검증은 Bean Validation 과 서비스 레이어에서 이중으로 수행한다.
     * 202 Accepted 반환 시 명령은 Kafka 에 삽입되었으나 로봇이 실행을 보장하지 않는다.</p>
     *
     * @param robotId 대상 로봇 식별자 (TURTLE-NNN 형식)
     * @param request 수동 제어 요청 DTO (linear_x, angular_z)
     * @return 202 Accepted + 명령 수락 응답
     */
    @PostMapping("/{robotId}/manual-control")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<SendRobotCommandResponse> issueManualControl(
            @PathVariable final String robotId,
            @Valid @RequestBody final IssueManualControlRequest request
    ) {
        final IssueManualControlUseCase.IssueManualControlResult result =
                this.manualControlService.issue(
                        new IssueManualControlUseCase.IssueManualControlCommand(
                                robotId,
                                request.linearX(),
                                request.angularZ()
                        )
                );

        final SendRobotCommandResponse response = new SendRobotCommandResponse(
                result.commandId(),
                robotId,
                "MANUAL_CONTROL",
                result.status()
        );

        return ResponseEntity.accepted().body(response);
    }
}
