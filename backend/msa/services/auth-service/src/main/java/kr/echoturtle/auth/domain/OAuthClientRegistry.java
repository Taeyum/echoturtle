package kr.echoturtle.auth.domain;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import kr.echoturtle.common.web.BusinessException;
import org.springframework.stereotype.Component;

/**
 * provider 이름으로 {@link OAuthClient} 구현체를 조회하는 레지스트리.
 *
 * <p>Spring 이 주입하는 {@code List<OAuthClient>} 를 대문자 provider 키 Map 으로 변환하여 관리한다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class OAuthClientRegistry {

    private final Map<String, OAuthClient> byProvider;

    /**
     * 등록된 모든 {@link OAuthClient} 구현체를 주입받아 레지스트리를 초기화한다.
     *
     * @param clients Spring 이 주입한 OAuthClient 구현체 목록
     */
    public OAuthClientRegistry(final List<OAuthClient> clients) {
        this.byProvider = clients.stream()
                .collect(Collectors.toUnmodifiableMap(
                        c -> c.provider().toUpperCase(),
                        c -> c
                ));
    }

    /**
     * provider 이름으로 {@link OAuthClient} 를 조회한다.
     *
     * @param provider OAuth provider 식별자 (대소문자 무관)
     * @return 해당 provider 의 OAuthClient 구현체
     * @throws BusinessException 지원하지 않는 provider 인 경우 (AUTH_002)
     */
    public OAuthClient resolve(final String provider) {
        final OAuthClient client = this.byProvider.get(provider == null ? "" : provider.toUpperCase());
        if (client == null) {
            throw new BusinessException(AuthErrorCode.UNSUPPORTED_PROVIDER, "지원하지 않는 provider: " + provider);
        }
        return client;
    }
}
