package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.util.Optional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

/**
 * {@code @KafkaListener} 메서드의 {@code ce_source} 헤더 파라미터 존재 여부를 baseline guardrail로 확인하는 ArchUnit rule을 제공한다.
 *
 * <p>v10 900 SSoT §5.2.2 Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 기반 신규 작성.</p>
 *
 * <p>모든 cross-service Kafka consumer는 비즈니스 로직 진입 전
 * {@code ce_source} 헤더를 검증하여 이벤트 위조(source spoofing)를 방지해야 한다.
 * 검증 실패 시 {@code event_source_mismatch_total} Prometheus 메트릭을 증가시키고
 * ERROR 로그를 남긴다.</p>
 *
 * <p><b>정확도 한계 (false negative 가능성)</b>: 본 rule은 {@code @Header("ce_source")}
 * 파라미터 존재 여부만 확인한다. 파라미터를 선언하고도 실제 검증 로직에서 사용하지 않는 경우
 * (parameter를 무시하는 경우) 위반을 감지하지 못한다.
 * consumer 단위 테스트에서 {@code ce_source} 검증 동작을 별도로 보장해야 한다.</p>
 *
 * @since v10 (900 SSoT §5.2.2 Rule 6 C2 KafkaConsumerMustVerifyCeSource)
 */
public final class KafkaConsumerMustVerifyCeSource {

    private static final String KAFKA_LISTENER = "org.springframework.kafka.annotation.KafkaListener";
    private static final String HEADER_ANNOTATION = "org.springframework.messaging.handler.annotation.Header";
    private static final String CE_SOURCE_HEADER = "ce_source";

    private KafkaConsumerMustVerifyCeSource() {
    }

    /**
     * 주어진 기본 패키지 하위에서 {@code @KafkaListener} 메서드의 {@code ce_source} 검증 강제 규칙을 반환한다.
     *
     * <p>규칙 위반 시 {@code event_source_mismatch_total} 메트릭 + ERROR 로그 기록이 권장된다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.robotcollectionservice"})
     * @return {@code @KafkaListener} 메서드의 {@code ce_source} 검증을 강제하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.2.2 Rule 6)
     */
    public static ArchRule forPackage(String basePackage) {
        return methods()
                .that().areAnnotatedWith(KAFKA_LISTENER)
                .and().areDeclaredInClassesThat().resideInAPackage(basePackage + "..")
                .should(new CeSourceVerificationCondition())
                .because("900 §5.2.2 Rule 6: Cross-service @KafkaListener는 CloudEvents ce_source 검증 필수. "
                        + "검증 실패 시 event_source_mismatch_total metric + ERROR 로그.")
                .as(basePackage + " — @KafkaListener ce_source 검증 강제 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE)");
    }

    /**
     * {@code @KafkaListener} 메서드에 {@code @Header("ce_source")} 파라미터가 있는지 확인하는 조건.
     */
    private static final class CeSourceVerificationCondition extends ArchCondition<JavaMethod> {

        CeSourceVerificationCondition() {
            super("have @Header(\"ce_source\") parameter for CloudEvents source verification");
        }

        @Override
        public void check(JavaMethod method, ConditionEvents events) {
            boolean hasCeSourceParam = method.getParameters().stream()
                    .anyMatch(KafkaConsumerMustVerifyCeSource::hasCeSourceHeaderAnnotation);

            if (!hasCeSourceParam) {
                events.add(SimpleConditionEvent.violated(method,
                        String.format("메서드 %s: @Header(\"%s\") 파라미터가 누락되었다. "
                                        + "CloudEvents ce_source 검증이 없으면 이벤트 위조에 취약하다. "
                                        + "900 §5.2.2 Rule 6 위반.",
                                method.getFullName(), CE_SOURCE_HEADER)));
            }
        }
    }

    /**
     * 주어진 파라미터가 {@code @Header("ce_source")} 어노테이션을 가지는지 확인한다.
     *
     * @param parameter 검사할 메서드 파라미터
     * @return {@code ce_source} Header 어노테이션이 있으면 {@code true}
     */
    private static boolean hasCeSourceHeaderAnnotation(JavaParameter parameter) {
        Optional<JavaAnnotation<JavaParameter>> headerAnnotation = parameter.getAnnotations().stream()
                .filter(a -> a.getRawType().getFullName().equals(HEADER_ANNOTATION))
                .findFirst();

        return headerAnnotation.map(annotation -> {
            Object value = annotation.get("value").orElse(null);
            return CE_SOURCE_HEADER.equals(value);
        }).orElse(false);
    }
}
