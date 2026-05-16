package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link UserServiceClient} 구현체.
 *
 * <p>user-service {@code POST /internal/users/promote} 를 동기 호출하여
 * 게스트 승격 또는 신규 사용자 생성 결과를 반환한다.</p>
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
     * @throws UserServiceUnavailableException user-service 가 5xx 응답이거나 응답 body/필수 필드(userId/role/accountState) 가 null 인 경우. userId null 은 옛 contract (`id` field) 잔재로 인한 contract drift 를 즉시 차단한다.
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
            return new UserContext(response.userId(), response.role(), response.accountState());
        } catch (final HttpServerErrorException ex) {
            log.error("user-service promote 호출 실패: status={}, body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new UserServiceUnavailableException("user-service promote 실패: " + ex.getStatusCode(), ex);
        }
    }
}
