package kr.echoturtle.monolithicapp.auth.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.auth.api.dto.TestAuthTokenRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.TestAuthTokenResponse;
import kr.echoturtle.monolithicapp.auth.application.TestJwtIssueUseCase;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenCommand;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발 환경에서 보호 API 검증용 Access JWT를 발급하는 컨트롤러.
 *
 * @since 2026-05-04
 */
@Profile("dev & test-auth")
@ConditionalOnProperty(prefix = "app.test.auth", name = "enabled", havingValue = "true")
@RestController
@RequestMapping("/test/auth")
public class TestAuthController {

    private final TestJwtIssueUseCase testJwtIssueUseCase;

    public TestAuthController(final TestJwtIssueUseCase testJwtIssueUseCase) {
        this.testJwtIssueUseCase = testJwtIssueUseCase;
    }

    /**
     * 테스트용 Access JWT를 발급한다.
     *
     * @param testAuthKey 테스트 토큰 발급 키
     * @param request     토큰 subject 요청
     * @return Bearer access token 응답
     */
    @PostMapping("/token")
    public TestAuthTokenResponse issueToken(
            @RequestHeader("X-Test-Auth-Key") final String testAuthKey,
            @Valid @RequestBody final TestAuthTokenRequest request) {
        final TestAuthTokenResult result = this.testJwtIssueUseCase.issue(
                testAuthKey,
                new TestAuthTokenCommand(
                        request.userId(),
                        request.role(),
                        request.accountState(),
                        request.guestId()
                )
        );
        return TestAuthTokenResponse.bearer(result.accessToken(), result.expiresIn());
    }
}
