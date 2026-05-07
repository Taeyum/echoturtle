package kr.echoturtle.monolithicapp.notification.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.notification.api.dto.CreateNotificationRequest;
import kr.echoturtle.monolithicapp.notification.api.dto.CreateNotificationResponse;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateResult;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 관리자 알림 컨트롤러.
 *
 * <p>운영 보조와 HTTP 회귀 테스트를 위한 수동 알림 생성을 제공한다.</p>
 *
 * @since 2026-05-07
 */
@RestController
@RequestMapping("/api/v1/admin/notifications")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class NotificationAdminController {

    private final NotificationAdminService notificationAdminService;

    /**
     * 지정 사용자에게 인앱 알림을 생성한다.
     *
     * @param requesterId 요청자 사용자 ID
     * @param request     알림 생성 요청
     * @return 생성 결과
     * @since 2026-05-07
     */
    @PostMapping
    public ResponseEntity<CreateNotificationResponse> create(
            @AuthenticationPrincipal(expression = "userId") final UUID requesterId,
            @Valid @RequestBody final CreateNotificationRequest request) {
        final NotificationCreateResult result = this.notificationAdminService.create(requesterId, request.toCommand());
        final HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(CreateNotificationResponse.from(result));
    }
}
