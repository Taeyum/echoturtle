package kr.echoturtle.monolithicapp;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 애플리케이션 컨텍스트 로드 스모크 테스트.
 *
 * <p>{@code test} 프로파일을 활성화하여 {@code dev} 설정을 상속받되
 * {@link kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuerNoopStub}이
 * 주입되도록 한다. 실제 DB/Redis/Mongo 인프라는 docker compose 또는 Testcontainers로
 * 사전 기동되어 있어야 한다.</p>
 *
 * <p>현재 단위 테스트 단계에서는 외부 인프라 의존성을 충족할 수 없어 비활성화한다.
 * Testcontainers 기반 인프라 부트스트랩 도입 후 재활성화한다.</p>
 *
 * @since 2026-04-24
 */
@Disabled("외부 인프라 의존 — Testcontainers 도입 후 활성화")
@SpringBootTest
@ActiveProfiles("test")
class MonolithicAppApplicationTests {

    @Test
    void contextLoads() {
    }

}
