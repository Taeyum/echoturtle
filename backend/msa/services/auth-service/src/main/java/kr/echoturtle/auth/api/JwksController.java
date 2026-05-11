package kr.echoturtle.auth.api;

import com.nimbusds.jose.jwk.JWKSet;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * JWKS(JSON Web Key Set) 공개 엔드포인트.
 *
 * <p>클라이언트 및 외부 서비스가 JWT 서명 검증에 사용할 RSA 공개키를 조회한다.
 * SecurityConfig 에서 {@code /.well-known/jwks.json} 은 permitAll 로 설정된다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequiredArgsConstructor
public class JwksController {

    private final JWKSet jwkSet;

    /**
     * JWKS JSON 을 반환한다. RSA 공개키만 포함한다.
     *
     * @return JWKS JSON 객체
     */
    @GetMapping(value = "/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> jwks() {
        return this.jwkSet.toJSONObject();
    }
}
