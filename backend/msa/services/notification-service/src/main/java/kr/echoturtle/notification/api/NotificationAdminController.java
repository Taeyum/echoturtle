package kr.echoturtle.notification.api;

import jakarta.validation.Valid;
import kr.echoturtle.notification.application.CreateNotificationCommand;
import kr.echoturtle.notification.application.CreateNotificationResult;
import kr.echoturtle.notification.application.NotificationAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;

/**
 * Admin 알림 발송 API 컨트롤러.
 *
 * <p>SUPER_ADMIN 역할만 접근 가능하다. 신규 발송이면 201, dedup 처리이면 200 을 반환한다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/admin/notifications")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class NotificationAdminController {

    private final NotificationAdminService notificationAdminService;

    /**
     * 알림을 생성한다.
     *
     * <p>dedup_key 기준 중복 발송 여부에 따라 응답 상태가 결정된다:
     * 신규 발송이면 201 Created, 이미 존재하는 알림이면 200 OK.</p>
     *
     * @param request 알림 생성 요청 DTO (Bean Validation 적용)
     * @return 201 (신규) 또는 200 (dedup) + {@link CreateNotificationResponse}
     * @since 2026-05-17
     */
    @PostMapping
    public ResponseEntity<CreateNotificationResponse> create(
            @Valid @RequestBody final CreateNotificationRequest request
    ) {
        final CreateNotificationCommand command = new CreateNotificationCommand(
                request.userId(),
                request.type(),
                request.title(),
                request.body(),
                request.linkUrl(),
                request.payload() != null ? request.payload() : Collections.emptyMap()
        );

        final CreateNotificationResult result = this.notificationAdminService.create(command);

        return switch (result) {
            case CreateNotificationResult.Inserted inserted ->
                    ResponseEntity
                            .status(HttpStatus.CREATED)
                            .body(new CreateNotificationResponse(inserted.notificationId(), true));
            case CreateNotificationResult.Existing existing ->
                    ResponseEntity
                            .ok(new CreateNotificationResponse(existing.notificationId(), false));
        };
    }
}
