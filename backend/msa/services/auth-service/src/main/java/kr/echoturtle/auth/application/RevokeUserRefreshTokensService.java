package kr.echoturtle.auth.application;

import java.util.UUID;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 특정 사용자의 모든 Refresh Token 을 폐기하는 서비스.
 *
 * <p>회원 탈퇴 등 계정 비활성화 이벤트 발생 시
 * Redis 기반 {@link RefreshTokenStore} 를 통해 해당 사용자의 모든 RT family 를 원자적으로 무효화한다.
 * 대상 family 가 없는 경우에도 멱등하게 처리된다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RevokeUserRefreshTokensService {

    private final RefreshTokenStore rtStore;

    /**
     * 지정한 사용자의 모든 Refresh Token family 를 폐기한다.
     *
     * <p>이미 폐기된 family 나 존재하지 않는 userId 에 대해서는 멱등하게 204 를 반환한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     */
    public void revokeAll(final UUID userId) {
        this.rtStore.revokeAllForUser(userId);
        log.info("사용자 RT 전체 폐기 완료: userId={}", userId);
    }
}
