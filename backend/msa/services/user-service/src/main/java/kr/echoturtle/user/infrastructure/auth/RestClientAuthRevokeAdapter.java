package kr.echoturtle.user.infrastructure.auth;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import kr.echoturtle.user.application.AuthRevokePort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link AuthRevokePort} 의 RestClient 기반 구현 (Hexagonal Architecture — Adapter).
 *
 * <p>auth-service 의 {@code DELETE /internal/auth/users/{userId}/refresh-tokens} 를 호출한다.
 * 3초 timeout 설정({@code authServiceClient} 빈) 내에서 실패 시 ERROR 로그와
 * {@code user.withdraw.auth-revoke-failure} 메트릭을 기록하고 예외를 삼킨다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
public class RestClientAuthRevokeAdapter implements AuthRevokePort {

    private final RestClient authServiceClient;
    private final Counter revokeFailureCounter;

    /**
     * RestClientAuthRevokeAdapter 를 생성한다.
     *
     * @param authServiceClient auth-service 호출용 RestClient
     * @param meterRegistry         Micrometer 레지스트리
     */
    public RestClientAuthRevokeAdapter(
            @Qualifier("authServiceClient") final RestClient authServiceClient,
            final MeterRegistry meterRegistry
    ) {
        this.authServiceClient = authServiceClient;
        this.revokeFailureCounter = Counter.builder("user.withdraw.auth-revoke-failure")
                .description("auth-service RT revoke 동기 호출 실패 횟수")
                .register(meterRegistry);
    }

    /**
     * auth-service 에 해당 사용자의 모든 Refresh Token 폐기를 요청한다.
     *
     * <p>204 또는 404(RT 없음) 응답은 성공으로 처리한다.
     * 네트워크 오류, timeout, 5xx 응답은 ERROR 로그와 메트릭만 기록하고 예외를 전파하지 않는다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     */
    @Override
    public void revokeAllRefreshTokens(final UUID userId) {
        try {
            this.authServiceClient.delete()
                    .uri("/internal/auth/users/{userId}/refresh-tokens", userId)
                    .retrieve()
                    .onStatus(
                            status -> !isSuccessOrNotFound(status),
                            (request, response) -> {
                                log.error(
                                        "auth-service RT revoke 실패 (non-2xx): userId={}, status={}",
                                        userId, response.getStatusCode());
                                this.revokeFailureCounter.increment();
                            }
                    )
                    .toBodilessEntity();
        } catch (final RestClientException ex) {
            log.error("auth-service RT revoke 호출 실패 (네트워크/타임아웃): userId={}, error={}", userId, ex.getMessage());
            this.revokeFailureCounter.increment();
        }
    }

    private boolean isSuccessOrNotFound(final HttpStatusCode status) {
        return status.is2xxSuccessful() || status == HttpStatus.NOT_FOUND;
    }
}
