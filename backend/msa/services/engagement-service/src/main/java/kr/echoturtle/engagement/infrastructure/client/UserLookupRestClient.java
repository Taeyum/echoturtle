package kr.echoturtle.engagement.infrastructure.client;

import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * user-service 배치 조회 REST adapter.
 *
 * <p>user-service {@code POST /api/v1/internal/users/summary/batch} 를 호출하여
 * 사용자 요약 정보를 일괄 조회한다. N+1 호출을 방지하기 위해 단일 HTTP 요청으로 다수의 ID 를 조회한다.</p>
 *
 * <p>user-service 가 응답 불능인 경우 {@link UserLookupResult.UpstreamDown} 을 반환하여
 * 호출자가 fallback 동작을 수행할 수 있도록 한다. 예외를 외부로 전파하지 않는다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
public class UserLookupRestClient implements UserLookupPort {

    private static final String BATCH_SUMMARY_PATH = "/internal/users/summary/batch";
    private static final String INTERNAL_SERVICE_HEADER = "X-Turtle-Internal-Service";
    private static final String INTERNAL_SERVICE_NAME = "engagement-service";

    private final RestClient restClient;

    /**
     * {@code user-service} 기본 URL 과 {@link RestClient.Builder} 를 주입받아 초기화한다.
     *
     * @param builder         Spring 자동 구성 {@link RestClient.Builder} 빈
     * @param userServiceUrl  user-service 기본 URL (예: {@code http://user-service:8080})
     */
    public UserLookupRestClient(
            final RestClient.Builder builder,
            @Value("${engagement.user-service.url:http://user-service:8080}") final String userServiceUrl) {
        this.restClient = builder
                .baseUrl(userServiceUrl)
                .build();
    }

    /**
     * {@inheritDoc}
     *
     * <p>user-service 가 {@code 5xx} 또는 네트워크 오류를 반환하면 {@link UserLookupResult.UpstreamDown} 으로
     * 감싸 반환한다. 빈 목록이 입력되면 즉시 빈 결과를 반환한다.</p>
     */
    @Override
    public UserLookupResult findAllByIds(final List<UUID> userIds) {
        Objects.requireNonNull(userIds, "userIds must not be null");
        if (userIds.isEmpty()) {
            return new UserLookupResult.Ok(Map.of());
        }
        try {
            BatchSummaryRequest request = new BatchSummaryRequest(userIds);
            BatchSummaryResponse response = this.restClient.post()
                    .uri(BATCH_SUMMARY_PATH)
                    .header(INTERNAL_SERVICE_HEADER, INTERNAL_SERVICE_NAME)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(BatchSummaryResponse.class);
            if (response == null || response.summaries() == null) {
                return new UserLookupResult.Ok(Map.of());
            }
            Map<UUID, UserSummaryView> summaryMap = response.summaries().stream()
                    .map(s -> new UserSummaryView(s.id(), s.accountState(), s.role(), s.nickname()))
                    .collect(Collectors.toMap(UserSummaryView::id, Function.identity()));
            return new UserLookupResult.Ok(summaryMap);
        } catch (final RestClientException e) {
            log.warn("user-service 조회 실패 — ids.size={}, error={}", userIds.size(), e.getMessage());
            return new UserLookupResult.UpstreamDown(e);
        } catch (final Exception e) {
            log.error("user-service 배치 조회 중 예상치 못한 오류 발생", e);
            return new UserLookupResult.UpstreamDown(e);
        }
    }

    // ─── 내부 HTTP 요청/응답 record ───────────────────────────────────────────

    private record BatchSummaryRequest(List<UUID> userIds) {}

    private record BatchSummaryResponse(List<UserSummaryDto> summaries) {}

    private record UserSummaryDto(UUID id, String accountState, String role, String nickname) {}
}
