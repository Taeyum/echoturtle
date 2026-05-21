package kr.echoturtle.monolithicapp._support;

import io.restassured.RestAssured;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.util.UUID;

/**
 * RestAssured 기반 end-to-end 계약 테스트 공통 베이스.
 *
 * <p>RANDOM_PORT로 애플리케이션을 구동하고, 각 테스트 메서드 실행 전
 * RestAssured의 baseURI·port를 자동으로 설정한다.
 * PostgreSQL Testcontainer는 {@link AbstractPostgresContainerTest} 부모에서 제공한다.</p>
 *
 * @since 2026-04-28
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractRestAssuredIntegrationTest extends AbstractPostgresContainerTest {

    @LocalServerPort
    int port;

    @Autowired
    JwtTokenIssuer jwtTokenIssuer;

    /**
     * 각 테스트 전 RestAssured 기본 접속 설정을 초기화한다.
     */
    @BeforeEach
    void setupRa() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = this.port;
        RestAssured.basePath = "";
    }

    /**
     * 지정 사용자 ID로 Access Token을 발급한다.
     *
     * @param userId  토큰 발급 대상 사용자 ID
     * @return 서명된 JWT Access Token 문자열
     */
    protected String issueAccessToken(final UUID userId) {
        return this.jwtTokenIssuer.issueAccess(userId, "USER", "ACTIVE", null);
    }
}
