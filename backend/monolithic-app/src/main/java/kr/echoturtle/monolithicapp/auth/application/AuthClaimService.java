package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.ClaimResponse;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.GuestSessionStore;
import kr.echoturtle.monolithicapp.integration.GuestClaimedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * USER 토큰과 GUEST_SESSION 쿠키를 동시에 보유한 경우 게스트 자격을 사용자에 흡수하는 서비스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>userId 검증 (USER 토큰 필수)</li>
 *   <li>{@link GuestSessionStore#resolve}로 guestId 조회</li>
 *   <li>guestId가 없으면 쿠키 stale 정리 응답 반환</li>
 *   <li>{@link GuestSessionStore#invalidate}로 쿠키 무효화</li>
 *   <li>트랜잭션 커밋 후 {@code afterCommit} 훅에서 {@link GuestClaimedEvent} 발행</li>
 * </ol>
 *
 * <p>설계 근거: API spec 100_auth-service-design-v4 §4</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthClaimService {

    private final GuestSessionStore guestStore;
    private final ApplicationEventPublisher events;

    /**
     * 게스트 자격을 등록 사용자에 흡수한다.
     *
     * @param userId          자격을 흡수할 등록 사용자 ID (null이면 USER 토큰 미보유로 예외 발생)
     * @param guestCookieValue GUEST_SESSION 쿠키 값
     * @return 자격 흡수 응답 (claimedGuestId가 null이면 이미 claim됐거나 쿠키 없음)
     * @throws BusinessException userId가 null인 경우 (AUTH_010)
     * @since 2026-04-23
     */
    @Transactional
    public ClaimResponse claim(final UUID userId, final String guestCookieValue) {
        if (userId == null) {
            throw new BusinessException(AuthErrorCode.TOKEN_INVALID, "USER 토큰이 필요합니다");
        }
        final Optional<UUID> guestIdOpt = this.guestStore.resolve(guestCookieValue);
        if (guestIdOpt.isEmpty()) {
            // 이미 claim됐거나 게스트 쿠키 없음 → 쿠키 stale 정리
            return new ClaimResponse(userId, null, true);
        }
        final UUID claimedGuestId = guestIdOpt.get();
        this.guestStore.invalidate(guestCookieValue);
        final GuestClaimedEvent event = new GuestClaimedEvent(userId, Instant.now());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                AuthClaimService.this.events.publishEvent(event);
            }
        });
        return new ClaimResponse(userId, claimedGuestId, true);
    }
}
