package kr.echoturtle.chatmedia.infrastructure.projection;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * RestClient 기반 user-service 내부 API 구현체.
 *
 * <p>{@code POST /internal/users/summary/batch} 를 호출하여 사용자 프로필 snapshot 을 일괄 조회한다.
 * HTTP 통신 실패(4xx/5xx/timeout) 시 {@link RestClientException} 을 throw 하며,
 * 호출자({@code UploaderProfileResolver}) 가 catch 후 fallback 처리한다.</p>
 *
 * <p>{@code chat-media.user-service.enabled=true} (기본값) 인 경우에만 활성화되어
 * {@link NoopUserServiceInternalClient} 보다 우선한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Primary
@Component
@ConditionalOnProperty(name = "chat-media.user-service.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class RestClientUserServiceInternalClient implements UserServiceInternalClient {

    @Qualifier("userServiceRestClient")
    private final RestClient restClient;

    /**
     * 사용자 ID 목록으로 user-service 에서 프로필 snapshot 을 일괄 조회한다.
     *
     * <p>응답의 {@code nickname} 이 null 인 사용자도 snapshot 으로 변환하여 포함한다.
     * nickname null 처리는 호출자({@link NicknameFallbackResolver}) 책임이다.</p>
     *
     * @param userIds 조회할 사용자 ID 목록
     * @return 프로필 snapshot 목록 (존재하지 않는 ID는 결과에서 제외)
     * @throws RestClientException HTTP 통신 실패(4xx/5xx/timeout) 시
     * @since 2026-05-19
     */
    @Override
    public List<UploaderProfileSnapshot> findAllByIdIn(final Collection<UUID> userIds) {
        final BatchSummaryRequest request = new BatchSummaryRequest(List.copyOf(userIds));

        final BatchSummaryResponse response = this.restClient.post()
                .uri("/internal/users/summary/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(BatchSummaryResponse.class);

        if (response == null || response.summaries() == null) {
            log.warn("user-service batch summary 응답이 null — userIds={}", userIds);
            return List.of();
        }

        return response.summaries().stream()
                .map(summary -> new UploaderProfileSnapshot(summary.id(), summary.nickname(), null, 0L))
                .toList();
    }

    /**
     * user-service {@code POST /internal/users/summary/batch} 요청 DTO.
     *
     * @param userIds 조회할 사용자 ID 목록
     * @since 2026-05-19
     */
    record BatchSummaryRequest(List<UUID> userIds) {}

    /**
     * user-service {@code POST /internal/users/summary/batch} 응답 DTO.
     *
     * @param summaries 사용자 요약 목록
     * @since 2026-05-19
     */
    record BatchSummaryResponse(List<UserSummary> summaries) {}

    /**
     * user-service 단일 사용자 요약 DTO.
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param role         사용자 역할
     * @param nickname     닉네임 (익명화 또는 미설정이면 null)
     * @since 2026-05-19
     */
    record UserSummary(UUID id, String accountState, String role, @Nullable String nickname) {}
}
