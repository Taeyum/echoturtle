package kr.echoturtle.auth.application;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenFamilyRepository;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 권한 변경 후 특정 사용자의 모든 Refresh Token 을 폐기하는 서비스.
 *
 * <p>권한 강등 즉시성을 위해 Redis(RT store) + DB(RefreshTokenFamily) 이중 폐기를 수행한다.
 * Redis 가 primary store 이며 DB 는 영속 감사 레코드로 활용된다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminRefreshTokenRevokeService {

    private final RefreshTokenStore rtStore;
    private final RefreshTokenFamilyRepository familyRepository;

    /**
     * 지정된 사용자의 모든 Refresh Token 을 즉시 폐기한다.
     *
     * <p>Redis RT store 에서 사용자 인덱스를 기준으로 모든 family 를 무효화하고,
     * DB RefreshTokenFamily 레코드도 함께 revoke 처리한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     * @since 2026-05-19
     */
    @Transactional
    public void revokeAllForUser(final UUID userId) {
        // Redis primary store 폐기 — 즉시 효과
        this.rtStore.revokeAllForUser(userId);

        // DB 감사 레코드 revoke
        final int revokedCount = this.familyRepository.revokeAllByUserId(userId, OffsetDateTime.now());
        log.info("관리자 RT 폐기 완료: userId={}, revokedFamilies={}", userId, revokedCount);
    }
}
