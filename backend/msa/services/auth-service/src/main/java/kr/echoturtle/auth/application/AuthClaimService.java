package kr.echoturtle.auth.application;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.auth.application.dto.ClaimResponse;
import kr.echoturtle.auth.infrastructure.guest.GuestSessionResolver;
import kr.echoturtle.auth.infrastructure.user.ClaimResultContext;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.infrastructure.user.UserServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * USER JWT와 GUEST_SESSION 쿠키를 동시에 보유한 경우 게스트 자격을 사용자에 흡수하는 유스케이스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>GUEST_SESSION 쿠키 값으로 {@link GuestSessionResolver#resolve}를 호출하여 guestId 조회</li>
 *   <li>guestId가 없으면 stale 쿠키 정리 응답 반환 (invalidateGuestSession=true)</li>
 *   <li>guestId가 있으면 user-service {@code POST /internal/users/{userId}/claim-guest} 호출</li>
 *   <li>응답으로 {@link ClaimResponse} 반환 (쿠키 만료 여부 포함)</li>
 * </ol>
 *
 * <p>트랜잭션 경계: user-service 동기 호출이 포함되므로 {@code @Transactional}을 선언하지 않는다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthClaimService {

    private final GuestSessionResolver guestSessionResolver;
    private final UserServiceClient userServiceClient;

    /**
     * 게스트 자격을 등록 사용자에 흡수한다.
     *
     * <p>GUEST_SESSION 쿠키가 없거나 만료된 경우에도 stale 정리 응답을 반환하여
     * 클라이언트가 쿠키를 안전하게 제거할 수 있도록 한다.</p>
     *
     * @param userId           자격을 흡수할 등록 사용자 ID (USER JWT에서 추출)
     * @param guestCookieValue GUEST_SESSION 쿠키 값 (null 허용 — 쿠키 없는 경우)
     * @return 자격 흡수 응답 (claimedGuestId가 null이면 stale 쿠키 정리 응답)
     */
    public ClaimResponse claim(final UUID userId, final String guestCookieValue) {
        final Optional<UUID> guestIdOpt = this.guestSessionResolver.resolve(guestCookieValue);
        if (guestIdOpt.isEmpty()) {
            // 쿠키 없음 또는 만료 — stale 정리 응답
            log.debug("GUEST_SESSION 쿠키 없음 또는 만료. stale 정리 응답 반환: userId={}", userId);
            return new ClaimResponse(userId, null, true);
        }

        final UUID guestId = guestIdOpt.get();
        log.info("게스트 자격 흡수 시작: userId={}, guestId={}", userId, guestId);

        final ClaimResultContext result;
        try {
            result = this.userServiceClient.claimGuest(userId, guestId);
        } catch (final UserServiceUnavailableException ex) {
            throw new kr.echoturtle.auth.application.UserServiceUnavailableException(ex.getMessage(), ex);
        }
        log.info("게스트 자격 흡수 완료: userId={}, claimedGuestId={}", userId, result.claimedGuestId());

        return new ClaimResponse(result.userId(), result.claimedGuestId(), result.invalidateGuestSession());
    }
}
