package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * {@code @Transactional} 범위 내 외부 I/O 호출을 방지하기 위한 baseline guardrail을 제공한다.
 *
 * <p>v10 900 SSoT §5.1 Rule 1 (NO_UNSUPPORTED_EXTERNAL_IO_IN_TX) 기반 신규 작성.</p>
 *
 * <p>트랜잭션 안에서 WebClient, RestTemplate, FCM, MinIO 등 외부 I/O를 호출하면
 * DB connection이 장시간 점유되어 Connection Pool 고갈 위험이 있다.
 * 외부 호출은 트랜잭션 커밋 이후 {@code @TransactionalEventListener}
 * 또는 Outbox 패턴을 통해 분리해야 한다.</p>
 *
 * <p><b>정확도 한계 (false negative 가능성)</b>: 본 rule은 클래스 레벨 또는
 * {@code forPackage()} 기반의 외부 I/O 클라이언트 의존 여부를 확인한다.
 * method-level {@code @Transactional} 이나 동적으로 등록된 transactional proxy는
 * 완전히 감지되지 않을 수 있다. 통합 테스트와 병행 사용을 권장한다.</p>
 *
 * @since v10 (900 SSoT §5.1 Rule 1 C2 NoExternalIoInTx)
 */
public final class NoExternalIoInTx {

    private static final String TRANSACTIONAL =
            "org.springframework.transaction.annotation.Transactional";

    private NoExternalIoInTx() {
    }

    /**
     * 주어진 기본 패키지 하위에서 {@code @Transactional} 메서드 내 외부 I/O 금지 규칙을 반환한다.
     *
     * <p>WebClient를 보유한 클래스에 {@code @Transactional} 어노테이션이 선언되면 위반이다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.userservice"})
     * @return {@code @Transactional} 범위 내 외부 I/O 호출을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.1 Rule 1)
     */
    public static ArchRule forPackage(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..")
                .should().dependOnClassesThat().haveFullyQualifiedName(
                        "org.springframework.web.reactive.function.client.WebClient")
                .andShould().beAnnotatedWith(TRANSACTIONAL)
                .because("900 §5.1 Rule 1: @Transactional 범위 내 외부 I/O 금지. "
                        + "WebClient/RestTemplate/FCM/MinIO는 트랜잭션 밖 @TransactionalEventListener 또는 Outbox 패턴으로 분리한다.")
                .as(basePackage + " — @Transactional 내 외부 I/O 호출 금지 (NO_UNSUPPORTED_EXTERNAL_IO_IN_TX)");
    }

    /**
     * 주어진 기본 패키지 하위에서 외부 I/O 클라이언트 의존을 보유한 클래스의
     * {@code @Transactional} 선언을 금지하는 규칙을 반환한다.
     *
     * <p>외부 I/O 클라이언트 목록: WebClient, RestTemplate, FirebaseMessaging, MinioClient.</p>
     *
     * @param basePackage 분석 대상 루트 패키지
     * @return 외부 I/O 클라이언트를 가진 클래스의 {@code @Transactional} 선언 금지 규칙
     * @since v10 (900 SSoT §5.1 Rule 1)
     */
    public static ArchRule noTransactionalOnExternalIoClasses(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..")
                .and().areAnnotatedWith(TRANSACTIONAL)
                .should().dependOnClassesThat().haveFullyQualifiedName(
                        "org.springframework.web.reactive.function.client.WebClient")
                .orShould().dependOnClassesThat().haveFullyQualifiedName(
                        "org.springframework.web.client.RestTemplate")
                .orShould().dependOnClassesThat().haveFullyQualifiedName(
                        "com.google.firebase.messaging.FirebaseMessaging")
                .orShould().dependOnClassesThat().haveFullyQualifiedName(
                        "io.minio.MinioClient")
                .because("900 §5.1 Rule 1: @Transactional 클래스에서 외부 I/O 클라이언트 직접 의존 금지.")
                .as(basePackage + " — @Transactional 클래스의 외부 I/O 클라이언트 의존 금지");
    }
}
