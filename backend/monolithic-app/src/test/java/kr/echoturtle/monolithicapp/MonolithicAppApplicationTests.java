package kr.echoturtle.monolithicapp;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 애플리케이션 컨텍스트 로드 스모크 테스트.
 *
 * <p>{@link AbstractIntegrationTest} 상속으로 Testcontainers PostgreSQL 기반의
 * 전체 ApplicationContext 로딩을 검증한다.</p>
 *
 * <p>S3는 {@code test} 프로파일이 활성화되면 {@code S3PresignedUrlIssuerNoopStub}이
 * 주입되어 실제 MinIO/S3 접속 없이 동작한다.</p>
 *
 * <p>Redis / MongoDB 는 현재 dev 인프라(application-dev.yml) 기본값을 사용하므로
 * 해당 서비스가 기동되어 있어야 한다. 완전한 격리가 필요하면 하위 베이스 클래스에
 * Redis/MongoDB 컨테이너를 추가한다.</p>
 *
 * @since 2026-04-25
 */
class MonolithicAppApplicationTests extends AbstractIntegrationTest {

    @Test
    @DisplayName("Testcontainers PostgreSQL 기반 전체 ApplicationContext 로딩 검증")
    void contextLoads() {
        // ApplicationContext 가 정상적으로 로드되면 테스트 통과
    }
}
