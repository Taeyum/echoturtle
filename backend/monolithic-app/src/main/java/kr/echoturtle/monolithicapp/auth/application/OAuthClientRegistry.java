package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * provider 이름으로 {@link OAuthClient} 구현체를 조회하는 레지스트리.
 *
 * <p>Spring이 주입하는 {@code List<OAuthClient>}를 대문자 provider 키 Map으로 변환하여 관리한다.</p>
 *
 * @since 2026-04-23
 */
@Component
public class OAuthClientRegistry {

    private final Map<String, OAuthClient> byProvider;

    /**
     * 등록된 모든 {@link OAuthClient} 구현체를 주입받아 레지스트리를 초기화한다.
     *
     * @param clients Spring이 주입한 OAuthClient 구현체 목록
     */
    public OAuthClientRegistry(final List<OAuthClient> clients) {
        this.byProvider = clients.stream()
                .collect(Collectors.toUnmodifiableMap(
                        c -> c.provider().toUpperCase(),
                        c -> c));
    }

    /**
     * provider 이름으로 {@link OAuthClient}를 조회한다.
     *
     * @param provider OAuth provider 식별자 (대소문자 무관)
     * @return 해당 provider의 OAuthClient 구현체
     * @throws BusinessException 지원하지 않는 provider인 경우 (AUTH_002)
     */
    public OAuthClient resolve(final String provider) {
        final OAuthClient client = this.byProvider.get(provider == null ? "" : provider.toUpperCase());
        if (client == null) {
            throw new BusinessException(AuthErrorCode.UNSUPPORTED_PROVIDER, "지원하지 않는 provider: " + provider);
        }
        return client;
    }
}
