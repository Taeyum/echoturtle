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
 * <p>2026-05 Phase 8: S3 / MinIO 의존성은 폐기됐다. IoT + 채팅 미디어 모두 호스트 로컬
 * 디스크 저장 패턴이며 ApplicationContext 로딩 시 외부 객체 스토리지 접속이 필요 없다.</p>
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
