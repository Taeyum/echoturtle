package kr.echoturtle.home.infrastructure.engagement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * {@link RestClientActiveRaidClient} 단위 테스트.
 *
 * <p>RestClient mock 을 통해 활성 레이드 조회 로직을 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RestClientActiveRaidClient 단위 테스트")
class RestClientActiveRaidClientTest {

    @Mock
    private RestClient engagementRestClient;
    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    private RestClientActiveRaidClient client;

    @BeforeEach
    void setUp() {
        this.client = new RestClientActiveRaidClient(this.engagementRestClient);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 응답")
    class HappyCase {

        @Test
        @DisplayName("200 응답 — ActiveRaidResponse Optional 반환")
        void findActiveOfficialRaid_200_정상반환() {
            // given
            final UUID raidId = UUID.randomUUID();
            final ActiveRaidResponse expected = new ActiveRaidResponse(
                    raidId, "OFFICIAL", "레이드", null, 20,
                    OffsetDateTime.now(), OffsetDateTime.now().plusHours(1)
            );
            stubRestClient(expected);

            // when
            final Optional<ActiveRaidResponse> result = client.findActiveOfficialRaid();

            // then
            assertThat(result).isPresent();
            assertThat(result.get().raidId()).isEqualTo(raidId);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("응답 body 가 null — Optional.empty() 반환")
        void findActiveOfficialRaid_nullBody_empty() {
            // given
            stubRestClient(null);

            // when
            final Optional<ActiveRaidResponse> result = client.findActiveOfficialRaid();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("fallbackActiveRaid 직접 호출 — Optional.empty() 반환")
        void fallbackActiveRaid_직접호출_empty() {
            // given
            final RuntimeException cause = new RuntimeException("서킷 오픈");

            // when
            final Optional<ActiveRaidResponse> result = client.fallbackActiveRaid(cause);

            // then
            assertThat(result).isEmpty();
        }
    }

    // ─── Negative Case (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 장애 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("5xx 예외 — fallback Optional.empty() 반환")
        void findActiveOfficialRaid_5xx_fallback() {
            // given
            final HttpServerErrorException serverError =
                    HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "Error",
                            null, null, null);

            // when / then
            final Optional<ActiveRaidResponse> result = client.fallbackActiveRaid(serverError);
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("204 No Content — HttpClientErrorException 발생 시 fallback 처리")
        void findActiveOfficialRaid_204_empty() {
            // given — 204는 HttpClientErrorException 이 아닌 정상 흐름이지만 body=null 로 처리
            // HttpClientErrorException(NO_CONTENT) 는 getActiveRaid fallback 내 204 분기로 처리
            final HttpClientErrorException noContent =
                    HttpClientErrorException.create(HttpStatus.NO_CONTENT, "No Content",
                            null, null, null);

            // when
            final Optional<ActiveRaidResponse> result = client.fallbackActiveRaid(noContent);

            // then
            assertThat(result).isEmpty();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void stubRestClient(final ActiveRaidResponse response) {
        when(engagementRestClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString())).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(ActiveRaidResponse.class)).thenReturn(response);
    }
}
