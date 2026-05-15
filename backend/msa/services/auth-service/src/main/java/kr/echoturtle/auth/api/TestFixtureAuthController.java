package kr.echoturtle.auth.api;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kr.echoturtle.auth.api.dto.TestFixtureLoginRequest;
import kr.echoturtle.auth.api.dto.TestFixtureLoginResponse;
import kr.echoturtle.auth.application.TestFixtureLoginUseCase;
import kr.echoturtle.auth.application.dto.TestFixtureLoginResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트 픽스처 인증 엔드포인트.
 *
 * <p>OAuth provider 를 우회하여 지정한 userId/role 로 즉시 {@code AUTH_SESSION} HttpOnly 쿠키와
 * Access JWT 를 발급한다. 로컬 E2E / 통합 테스트 환경에서만 활성화된다.</p>
 *
 * <p>보안 격리 3단계:</p>
 * <ol>
 *   <li>{@code @Profile("local")} — prod/dev/test 클래스패스 자체 비활성</li>
 *   <li>{@code @ConditionalOnProperty(auth.test-fixture.enabled=true)} — local 프로파일에서도
 *       프로퍼티 미설정 시 비활성</li>
 *   <li>Path {@code /internal/test-fixture/...} — Gateway {@code /api/v1/**} 외부라 외부 호출 차단</li>
 * </ol>
 *
 * @since 2026-05-14
 */
@Profile("local")
@ConditionalOnProperty(name = "auth.test-fixture.enabled", havingValue = "true")
@RestController
@RequestMapping("/internal/test-fixture/auth")
@RequiredArgsConstructor
public class TestFixtureAuthController {

    private final TestFixtureLoginUseCase fixtureLogin;
    private final AuthCookieFactory cookieFactory;

    /**
     * 요청된 userId/role 로 JWT 를 즉시 발급하고 {@code AUTH_SESSION} 쿠키를 부착한다.
     *
     * <p>JWT {@code sub} 클레임에 userId 를 직접 설정한다.
     * userId 가 UUID 형식이 아닌 경우 무작위 UUID 를 생성하여 사용한다.
     * {@code accountState} 는 {@code REGISTERED} 로 고정된다.</p>
     *
     * @param req      테스트 픽스처 로그인 요청 (userId, role)
     * @param response {@code AUTH_SESSION} Set-Cookie 부착용 서블릿 응답
     * @return 200 OK + 발급된 userId, role, accessToken
     * @since 2026-05-14
     */
    @PostMapping("/login")
    public ResponseEntity<TestFixtureLoginResponse> fixtureLogin(
            @Valid @RequestBody final TestFixtureLoginRequest req,
            final HttpServletResponse response
    ) {
        final TestFixtureLoginResult result = this.fixtureLogin.login(req.userId(), req.role());

        response.addHeader("Set-Cookie",
                this.cookieFactory.buildAuthSessionCookie(result.accessToken()).toString());

        return ResponseEntity.ok(
                new TestFixtureLoginResponse(result.userId(), result.role(), result.accessToken())
        );
    }
}
