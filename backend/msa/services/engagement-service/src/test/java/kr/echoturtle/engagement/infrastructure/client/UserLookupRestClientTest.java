package kr.echoturtle.engagement.infrastructure.client;

import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link UserLookupRestClient} Spring {@code @RestClientTest} 슬라이스 테스트.
 *
 * <p>{@link MockRestServiceServer} 로 user-service HTTP 응답을 시뮬레이션한다.
 * Happy / Fallback(500) / 빈 목록 케이스를 검증한다.</p>
 *
 * @since 2026-05-17
 */
@RestClientTest(UserLookupRestClient.class)
@TestPropertySource(properties = "engagement.user-service.url=http://test-user-service")
@DisplayName("UserLookupRestClient @RestClientTest")
class UserLookupRestClientTest {

    @Autowired
    MockRestServiceServer server;

    @Autowired
    UserLookupRestClient client;

    @Nested
    @DisplayName("Happy: 정상 응답")
    class HappyPath {

        @Test
        @DisplayName("user-service 200 응답 → Ok(summaries) 반환")
        void findAllByIds_serverReturns200_returnsOk() {
            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();
            String json = """
                    {"summaries":[
                      {"id":"%s","accountState":"REGISTERED","role":"USER","nickname":"홍길동"},
                      {"id":"%s","accountState":"REGISTERED","role":"ADMIN","nickname":"이순신"}
                    ]}
                    """.formatted(id1, id2);

            server.expect(requestTo("http://test-user-service/internal/users/summary/batch"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X-Turtle-Internal-Service", "engagement-service"))
                    .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

            UserLookupResult result = client.findAllByIds(List.of(id1, id2));

            assertThat(result).isInstanceOf(UserLookupResult.Ok.class);
            UserLookupResult.Ok ok = (UserLookupResult.Ok) result;
            assertThat(ok.summaries()).hasSize(2);
            assertThat(ok.summaries().get(id1).nickname()).isEqualTo("홍길동");
            assertThat(ok.summaries().get(id2).nickname()).isEqualTo("이순신");
        }

        @Test
        @DisplayName("빈 summaries 응답 → Ok(빈 맵) 반환")
        void findAllByIds_emptySummaries_returnsEmptyOk() {
            UUID id = UUID.randomUUID();
            server.expect(requestTo("http://test-user-service/internal/users/summary/batch"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("{\"summaries\":[]}", MediaType.APPLICATION_JSON));

            UserLookupResult result = client.findAllByIds(List.of(id));

            assertThat(result).isInstanceOf(UserLookupResult.Ok.class);
            assertThat(((UserLookupResult.Ok) result).summaries()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("빈 userIds → HTTP 호출 없이 Ok(빈 맵) 즉시 반환")
        void findAllByIds_emptyList_returnsEmptyWithoutHttp() {
            UserLookupResult result = client.findAllByIds(List.of());

            assertThat(result).isInstanceOf(UserLookupResult.Ok.class);
            assertThat(((UserLookupResult.Ok) result).summaries()).isEmpty();
            server.verify(); // 실제 HTTP 요청이 없었음을 검증
        }
    }

    @Nested
    @DisplayName("Negative: fallback 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("user-service 500 응답 → UpstreamDown 반환 (예외 전파 없음)")
        void findAllByIds_serverReturns500_returnsUpstreamDown() {
            UUID id = UUID.randomUUID();
            server.expect(requestTo("http://test-user-service/internal/users/summary/batch"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withServerError());

            UserLookupResult result = client.findAllByIds(List.of(id));

            assertThat(result).isInstanceOf(UserLookupResult.UpstreamDown.class);
        }
    }
}
