package kr.echoturtle.monolithicapp.notification.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.api.dto.PushSubscriptionRequest;
import kr.echoturtle.monolithicapp.notification.api.dto.PushSubscriptionResponse;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionResult;
import kr.echoturtle.monolithicapp.notification.application.service.PushSubscriptionService;
import lombok.RequiredArgsConstructor;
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
 * 푸시 구독 등록 및 비활성화 컨트롤러.
 *
 * <p>브라우저 PushManager 가 발급한 subscription 을 서버에 보관하여,
 * 알림 발생 시 사용자 단말로 web push payload 를 전송하는 기반을 제공한다.
 * 두 endpoint 모두 {@code ROLE_USER} 만 접근 가능하며 GUEST 는 차단된다.</p>
 *
 * @since 2026-05-07
 */
@RestController
@RequestMapping("/api/v1/push-subscriptions")
@RequiredArgsConstructor
public class PushSubscriptionController {

    private final PushSubscriptionService pushSubscriptionService;

    /**
     * 현재 인증 사용자의 푸시 구독을 등록하거나 갱신한다.
     *
     * <p>같은 endpoint 가 이미 존재하면 owner / keys / expires_at 을 갱신하고 (upsert),
     * 미존재 시 새 구독을 생성한다. 신규/갱신 모두 200 OK 를 반환한다.</p>
     *
     * @param principal 현재 인증 사용자
     * @param request   브라우저 PushSubscription 의 endpoint / keys / expirationTime
     * @return 저장된 subscriptionId 와 사용자 메시지
     * @since 2026-05-07
     */
    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<PushSubscriptionResponse> upsert(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final PushSubscriptionRequest request) {
        final PushSubscriptionResult result =
                this.pushSubscriptionService.upsert(request.toCommand(principal.userId()));
        return ResponseEntity.ok(PushSubscriptionResponse.from(result));
    }

    /**
     * 현재 인증 사용자 소유 푸시 구독을 비활성화한다 (soft delete).
     *
     * <p>존재하지 않거나 타인 소유여도 동일한 204 No Content 응답을 반환하여 ID 존재 정보를 노출하지 않는다.
     * 이미 비활성화된 구독에 대한 재호출도 멱등하게 성공으로 응답한다.</p>
     *
     * @param principal      현재 인증 사용자
     * @param subscriptionId 비활성화 대상 구독 ID (UUID)
     * @return 본문 없는 204 응답
     * @since 2026-05-07
     */
    @DeleteMapping("/{subscriptionId}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PathVariable final UUID subscriptionId) {
        this.pushSubscriptionService.delete(principal.userId(), subscriptionId);
        return ResponseEntity.noContent().build();
    }
}
