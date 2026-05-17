package kr.echoturtle.notification.api;

import jakarta.validation.Valid;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.notification.application.PushSubscriptionResult;
import kr.echoturtle.notification.application.PushSubscriptionService;
import kr.echoturtle.notification.application.PushSubscriptionUpsertCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Push 구독 CRUD API 컨트롤러.
 *
 * <p>GUEST 및 익명 사용자는 {@code @PreAuthorize("hasRole('USER')")} 로 차단된다.
 * Delete 는 4가지 케이스(본인 활성 / 타인 / 이미 비활성 / 미존재) 모두 멱등하게 204 를 반환한다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/push-subscriptions")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class PushSubscriptionController {

    private final PushSubscriptionService pushSubscriptionService;

    /**
     * Push 구독을 등록하거나 기존 구독을 갱신한다.
     *
     * @param request   Push 구독 요청 DTO (Bean Validation 적용)
     * @param principal 인증된 사용자 principal
     * @return 201 Created + 저장된 구독 ID 와 안내 메시지
     * @since 2026-05-17
     */
    @PostMapping
    public ResponseEntity<PushSubscriptionResponse> upsert(
            @Valid @RequestBody final PushSubscriptionRequest request,
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                principal.userId(),
                request.endpoint(),
                request.expirationTime(),
                request.keys().p256dh(),
                request.keys().auth()
        );

        final PushSubscriptionResult result = this.pushSubscriptionService.upsert(command);
        final PushSubscriptionResponse response = PushSubscriptionResponse.of(result.subscriptionId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Push 구독을 소프트 삭제한다.
     *
     * <p>다음 4가지 케이스 모두 204 를 반환한다 (멱등):
     * 본인 활성 구독 삭제 / 타인 구독 요청 / 이미 비활성 구독 / 미존재 구독.</p>
     *
     * @param subscriptionId 삭제 대상 구독 UUID
     * @param principal      인증된 사용자 principal
     * @return 204 No Content
     * @since 2026-05-17
     */
    @DeleteMapping("/{subscriptionId}")
    public ResponseEntity<Void> delete(
            @PathVariable final UUID subscriptionId,
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        this.pushSubscriptionService.delete(subscriptionId, principal.userId());
        return ResponseEntity.noContent().build();
    }
}
