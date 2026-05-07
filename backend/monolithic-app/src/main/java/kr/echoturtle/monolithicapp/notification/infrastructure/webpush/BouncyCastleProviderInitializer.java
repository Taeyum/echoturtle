package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import jakarta.annotation.PostConstruct;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;

import java.security.Security;

/**
 * BouncyCastle JCE provider 를 애플리케이션 기동 시 1 회 등록한다.
 *
 * <p>웹 푸시 VAPID 서명 (ECDSA P-256) 에 BouncyCastle 이 필요하므로
 * {@link WebPushJavaClient} Bean 생성 이전에 provider 가 등록되어야 한다.
 * 등록은 idempotent 하게 처리되어 Spring DevTools / 통합 테스트의 다중 호출에도 안전하다.</p>
 *
 * @since 2026-05-07
 */
@Component
public class BouncyCastleProviderInitializer {

    /**
     * BouncyCastle provider 가 미등록 상태일 때만 {@link Security} 에 등록한다.
     */
    @PostConstruct
    public void register() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }
}
