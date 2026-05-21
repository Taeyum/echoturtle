package kr.echoturtle.auth.api.internal;

import java.util.UUID;
import kr.echoturtle.auth.application.AdminRefreshTokenRevokeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내부 서비스 전용 Refresh Token 일괄 폐기 컨트롤러.
 *
 * <p>{@code /internal/**} 경로는 auth-service SecurityConfig 에서 denyAll 기본 정책이 적용되므로
 * 이 경로를 permitAll 에 추가해야 한다. k3s NetworkPolicy 로 클러스터 외부 접근이 차단된다.</p>
 *
 * @since 2026-05-19
 */
@RestController
@RequestMapping("/internal/auth/users")
@RequiredArgsConstructor
public class AdminTokenRevokeController {

    private final AdminRefreshTokenRevokeService revokeService;

    /**
     * 지정 사용자의 모든 Refresh Token 을 즉시 폐기한다.
     *
     * <p>user-service 가 권한 변경 후 트랜잭션 commit 이후에 호출한다.
     * Redis RT store + DB RefreshTokenFamily 이중 폐기를 수행한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     * @return 204 No Content
     * @since 2026-05-19
     */
    @DeleteMapping("/{userId}/refresh-tokens")
    public ResponseEntity<Void> revokeAllRefreshTokens(@PathVariable UUID userId) {
        this.revokeService.revokeAllForUser(userId);
        return ResponseEntity.noContent().build();
    }
}
