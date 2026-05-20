package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link UserServiceClient} 구현체.
 *
 * <p>user-service 내부 API를 동기 호출하여 게스트 승격/신규 사용자 생성 및 사용자 스냅샷 조회를 수행한다.</p>
 *
 * <p>헤더 {@code X-Turtle-Internal-Service: auth-service} 를 붙여
 * user-service 가 internal-service 권한으로 처리하게 한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebClientUserServiceClient implements UserServiceClient {

    private final RestClient userServiceRestClient;

    /**
     * {@inheritDoc}
     *
     * @throws UserServiceUnavailableException user-service 가 5xx 응답이거나 connect/read timeout 또는
     *         network I/O 오류가 발생한 경우, 또는 응답 body/필수 필드(userId/role/accountState/wasNewlyCreated)
     *         가 null 인 경우. userId null 은 옛 contract ({@code id} field) 잔재, wasNewlyCreated null 은
     *         구버전 user-service 응답으로 인한 contract drift 를 즉시 차단한다.
     */
    @Override
    public UserContext promoteOrCreate(
            final UUID guestId,
            final String provider,
            final String externalId,
            final String email,
            final String nickname
    ) {
        final PromoteRequest requestBody = new PromoteRequest(guestId, provider, externalId, email, nickname);
        try {
            final PromoteResponse response = this.userServiceRestClient.post()
                    .uri("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .body(requestBody)
                    .retrieve()
                    .body(PromoteResponse.class);
            if (response == null) {
                throw new UserServiceUnavailableException("user-service promote 응답이 null 입니다");
            }
            if (response.userId() == null) {
                throw new UserServiceUnavailableException(
                        "user-service promote 응답에 필수 field userId 가 없습니다 (contract drift — 옛 `id` field 가능성)"
                );
            }
            if (response.role() == null || response.accountState() == null) {
                throw new UserServiceUnavailableException(
                        "user-service promote 응답에 필수 field 가 비어 있습니다: role=" + response.role()
                                + ", accountState=" + response.accountState()
                );
            }
            if (response.wasNewlyCreated() == null) {
                throw new UserServiceUnavailableException(
                        "user-service promote 응답에 필수 field wasNewlyCreated 가 없습니다 — "
                                + "구버전 응답 또는 rolling deploy 중 contract drift 가능성"
                );
            }
            return new UserContext(
                    response.userId(),
                    response.role(),
                    response.accountState(),
                    response.email(),
                    response.nickname(),
                    response.profileImageUrl(),
                    response.guestId(),
                    response.promotedAt(),
                    response.anonymizedAt(),
                    response.lastActiveAt(),
                    response.createdAt(),
                    response.wasNewlyCreated()
            );
        } catch (final HttpServerErrorException ex) {
            log.error("user-service promote 호출 실패: status={}, body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new UserServiceUnavailableException("user-service promote 실패: " + ex.getStatusCode(), ex);
        } catch (final ResourceAccessException ex) {
            log.error("user-service promote I/O 실패 (timeout/network): {}", ex.getMessage());
            throw new UserServiceUnavailableException("user-service promote I/O 실패: " + ex.getMessage(), ex);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws UserServiceUnavailableException user-service 가 4xx(404 포함) 또는 5xx 응답이거나 connect/read timeout
     *         또는 network I/O 오류가 발생한 경우, 또는 응답 body 가 null 인 경우.
     *         404 는 사용자 미존재 또는 익명화 계정으로 fail-closed 정책에 따라 예외를 던진다.
     */
    @Override
    public UserSnapshotContext getSnapshot(final UUID userId) {
        try {
            final UserSnapshotResponse response = this.userServiceRestClient.get()
                    .uri("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .retrieve()
                    .body(UserSnapshotResponse.class);
            if (response == null) {
                throw new UserServiceUnavailableException("user-service snapshot 응답이 null 입니다: userId=" + userId);
            }
            if (response.userId() == null || response.accountState() == null) {
                throw new UserServiceUnavailableException(
                        "user-service snapshot 응답에 필수 field 가 비어 있습니다: userId=" + userId);
            }
            return new UserSnapshotContext(response.userId(), response.role(), response.accountState(),
                    response.anonymizedAt());
        } catch (final HttpClientErrorException ex) {
            log.warn("user-service snapshot 호출 실패 (4xx): userId={}, status={}", userId, ex.getStatusCode());
            throw new UserServiceUnavailableException(
                    "user-service snapshot 실패: userId=" + userId + ", status=" + ex.getStatusCode(), ex);
        } catch (final HttpServerErrorException ex) {
            log.error("user-service snapshot 호출 실패 (5xx): userId={}, status={}", userId, ex.getStatusCode());
            throw new UserServiceUnavailableException(
                    "user-service snapshot 실패: userId=" + userId + ", status=" + ex.getStatusCode(), ex);
        } catch (final ResourceAccessException ex) {
            log.error("user-service snapshot I/O 실패 (timeout/network): userId={}, message={}", userId, ex.getMessage());
            throw new UserServiceUnavailableException(
                    "user-service snapshot I/O 실패: userId=" + userId + ", message=" + ex.getMessage(), ex);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws UserServiceUnavailableException user-service 가 5xx 응답이거나 connect/read timeout
     *         또는 network I/O 오류, 또는 응답 body 가 null 인 경우
     */
    @Override
    public ClaimResultContext claimGuest(final UUID userId, final UUID guestId) {
        final ClaimGuestRequest requestBody = new ClaimGuestRequest(guestId);
        try {
            final ClaimGuestResponse response = this.userServiceRestClient.post()
                    .uri("/internal/users/{userId}/claim-guest", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .body(requestBody)
                    .retrieve()
                    .body(ClaimGuestResponse.class);
            if (response == null) {
                throw new UserServiceUnavailableException("user-service claim-guest 응답이 null 입니다: userId=" + userId);
            }
            if (response.userId() == null) {
                throw new UserServiceUnavailableException(
                        "user-service claim-guest 응답에 필수 field userId 가 없습니다: userId=" + userId);
            }
            return new ClaimResultContext(response.userId(), response.claimedGuestId(), response.invalidateGuestSession());
        } catch (final HttpServerErrorException ex) {
            log.error("user-service claim-guest 호출 실패 (5xx): userId={}, status={}", userId, ex.getStatusCode());
            throw new UserServiceUnavailableException(
                    "user-service claim-guest 실패: userId=" + userId + ", status=" + ex.getStatusCode(), ex);
        } catch (final ResourceAccessException ex) {
            log.error("user-service claim-guest I/O 실패 (timeout/network): userId={}, message={}", userId, ex.getMessage());
            throw new UserServiceUnavailableException(
                    "user-service claim-guest I/O 실패: userId=" + userId + ", message=" + ex.getMessage(), ex);
        }
    }

    /**
     * user-service {@code GET /internal/users/{userId}/snapshot} 응답 body.
     *
     * @param userId       사용자 ID
     * @param role         사용자 역할 (GUEST 상태이면 null)
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param anonymizedAt 익명화 시각 (활성 사용자이면 null)
     */
    private record UserSnapshotResponse(
            UUID userId,
            String role,
            String accountState,
            java.time.OffsetDateTime anonymizedAt
    ) {}

    /**
     * user-service {@code POST /internal/users/{userId}/claim-guest} 요청 body.
     *
     * @param guestId 흡수 대상 게스트 사용자 ID
     */
    private record ClaimGuestRequest(UUID guestId) {}

    /**
     * user-service {@code POST /internal/users/{userId}/claim-guest} 응답 body.
     *
     * @param userId                 자격을 흡수한 등록 사용자 ID
     * @param claimedGuestId         흡수된 게스트 사용자 ID (이미 흡수된 경우 null)
     * @param invalidateGuestSession GUEST_SESSION 쿠키를 만료시켜야 하는지 여부
     */
    private record ClaimGuestResponse(
            UUID userId,
            UUID claimedGuestId,
            boolean invalidateGuestSession
    ) {}
}
