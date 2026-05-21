package kr.echoturtle.monolithicapp.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * application-{profile}.yml 의 auth.csrf.* 설정을 바인딩한다.
 *
 * <pre>
 * auth:
 *   csrf:
 *     allowed-origins:
 *       - https://echoturtle.kr
 *       - http://localhost:5173
 * </pre>
 *
 * <p>Fetch Metadata 기반 CSRF 필터에서 Origin 헤더 허용 목록으로 사용한다.
 * 와일드카드는 절대 허용하지 않으며 exact match 방식으로만 검증한다.</p>
 *
 * @param allowedOrigins CSRF 방어에 허용할 정확한 Origin 문자열 목록
 * @since 2026-04-30
 */
@ConfigurationProperties(prefix = "auth.csrf")
public record CsrfOriginAllowlistProperties(List<String> allowedOrigins) {

    /**
     * Null-safe 보장. 비어있으면 빈 리스트로 정규화한다.
     *
     * @param allowedOrigins 사용자 입력
     */
    public CsrfOriginAllowlistProperties {
        allowedOrigins = (allowedOrigins == null || allowedOrigins.isEmpty())
                ? List.of()
                : List.copyOf(allowedOrigins);
    }
}
