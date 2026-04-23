package kr.echoturtle.monolithicapp.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * application-{profile}.yml 의 cors.* 설정을 바인딩한다.
 *
 * <pre>
 * cors:
 *   allowed-origins:
 *     - http://localhost:3000
 *     - https://app.echoturtle.kr
 * </pre>
 *
 * @param allowedOrigins 허용할 Origin 패턴 목록
 * @since 2026-04-22
 */
@ConfigurationProperties(prefix = "cors")
public record CorsProperties(List<String> allowedOrigins) {

    /**
     * Null-safe 보장. 비어있으면 빈 리스트로 정규화한다.
     *
     * @param allowedOrigins 사용자 입력
     */
    public CorsProperties {
        allowedOrigins = (allowedOrigins == null || allowedOrigins.isEmpty())
                ? List.of()
                : List.copyOf(allowedOrigins);
    }
}
