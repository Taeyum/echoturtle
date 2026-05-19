package kr.echoturtle.robotdevice.api;

import jakarta.validation.Valid;
import java.util.UUID;
import kr.echoturtle.robotdevice.application.AdminRobotCommandService;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandRequest;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 로봇 명령 발행 REST 컨트롤러.
 *
 * <p>ROLE_ADMIN 권한을 가진 사용자만 호출할 수 있다.
 * 명령은 Kafka Outbox 를 통해 비동기 발행되며 202 Accepted 를 반환한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/robots")
public class AdminRobotCommandController {

    private final AdminRobotCommandService adminCommandService;

    /**
     * 지정한 로봇에 명령을 발행한다.
     *
     * <p>{@code X-Idempotency-Key} 헤더가 있으면 해당 값을 commandId 로 사용한다.
     * 헤더가 없으면 UUID v4 를 자동 생성한다.</p>
     *
     * @param robotId        대상 로봇 식별자 (TURTLE-NNN 형식)
     * @param idempotencyKey 멱등성 키 (선택, 미제공 시 자동 생성)
     * @param request        명령 요청 DTO
     * @return 202 Accepted + 명령 수락 응답
     */
    @PostMapping("/{robotId}/commands")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<SendRobotCommandResponse> sendCommand(
            @PathVariable final String robotId,
            @RequestHeader(value = "X-Idempotency-Key", required = false) final String idempotencyKey,
            @Valid @RequestBody final SendRobotCommandRequest request
    ) {
        final String commandId = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey
                : UUID.randomUUID().toString();

        final SendRobotCommandResponse response =
                this.adminCommandService.sendCommand(robotId, commandId, request);

        return ResponseEntity.accepted().body(response);
    }
}
