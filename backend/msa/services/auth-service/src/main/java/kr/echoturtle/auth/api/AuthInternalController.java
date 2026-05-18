package kr.echoturtle.auth.api;

import java.util.UUID;
import kr.echoturtle.auth.application.RevokeUserRefreshTokensService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * auth-service 내부 서비스 전용 엔드포인트.
 *
 * <p>Gateway 라우트 외부({@code /internal/**})에 위치하여 외부 클라이언트에서 직접 호출할 수 없다.
 * {@code X-Turtle-Internal-Service} 헤더를 통한 서비스 간 호출만 허용된다.</p>
 *
 * @since 2026-05-19
 */
@RestController
@RequestMapping("/internal/auth")
@RequiredArgsConstructor
public class AuthInternalController {

    private final RevokeUserRefreshTokensService revokeService;

    /**
     * 지정한 사용자의 모든 Refresh Token 을 즉시 폐기한다.
     *
     * <p>회원 탈퇴 등 계정 비활성화 시 user-service 가 트랜잭션 commit 직후 호출한다.
     * 대상 RT 가 존재하지 않는 경우에도 멱등하게 204 를 반환한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     * @return 204 No Content
     */
    @DeleteMapping("/users/{userId}/refresh-tokens")
    public ResponseEntity<Void> revokeUserRefreshTokens(
            @PathVariable final UUID userId
    ) {
        this.revokeService.revokeAll(userId);
        return ResponseEntity.noContent().build();
    }
}
