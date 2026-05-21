package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

/**
 * 같은 서비스 내 producer와 consumer가 동일 Kafka topic을 사용하는 self-consume 패턴에 대한
 * baseline guardrail을 제공하는 ArchUnit rule이다.
 *
 * <p>v10 900 SSoT §5.2.1 Rule 5 (NO_SELF_CONSUME) 기반 신규 작성.</p>
 *
 * <p>같은 서비스 내에서 Kafka self-consume은 Saga 루프, 무한 재처리 등
 * 예측 불가능한 동작을 유발한다. 같은 서비스 내 모듈 간 통신은
 * {@code @TransactionalEventListener} 또는 Spring Modulith
 * {@code @ApplicationModuleListener}를 사용한다.</p>
 *
 * <p>예외 topic: 같은 서비스 내 서로 다른 Modulith module 간 통신은 §5.2.5에서 허용.
 * 예외 목록은 {@link #forPackageWithExceptions(String, Set)}으로 주입한다.</p>
 *
 * <p><b>정확도 한계 (false negative 가능성)</b>: producer topic 수집은
 * {@code KafkaTemplate.send()} 를 호출하는 클래스의 {@code static final String} 필드에
 * {@code reflect()}을 적용하여 실제 String 값을 읽는다.
 * 다음 경우 감지하지 못한다: (1) {@code TurtleTopics.X} 같은 외부 constant 참조,
 * (2) outbox 기반 발행({@code KafkaTemplate.send} 직접 호출 아님),
 * (3) 동적으로 결정되는 topic. 본 rule은 명시적 직접 발행 패턴만 감지한다.
 * 정확한 topic 이름 규약은 후속 ADR {@code adr-event-naming-convention.md}에서 확정된다.</p>
 *
 * @since v10 (900 SSoT §5.2.1 Rule 5 C2 NoSelfConsume)
 */
public final class NoSelfConsume {

    private static final String KAFKA_TEMPLATE_FQN =
            "org.springframework.kafka.core.KafkaTemplate";
    private static final String KAFKA_LISTENER_FQN =
            "org.springframework.kafka.annotation.KafkaListener";
    private static final String SEND_METHOD = "send";

    /**
     * 기본 예외 topic 목록 — Engagement Modulith 내부 module 간 통신 허용 (§5.2.5).
     *
     * <p>topic 이름은 turtle.* prefix + kebab-case 표준을 따른다 (registry.yaml 기준).
     * 정확한 topic 이름은 후속 ADR {@code adr-event-naming-convention.md}에서 확정된다.</p>
     */
    public static final Set<String> DEFAULT_EXCEPTIONS = Set.of(
            "turtle.engagement.leveled-up.v1",
            "turtle.engagement.badge-earned.v1"
    );

    private NoSelfConsume() {
    }

    /**
     * 주어진 기본 패키지 하위에서 Kafka self-consume 금지 규칙을 반환한다.
     *
     * <p>기본 예외 topic({@link #DEFAULT_EXCEPTIONS})을 적용한다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.engagementservice"})
     * @return Kafka self-consume을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.2.1 Rule 5)
     */
    public static ArchRule forPackage(String basePackage) {
        return forPackageWithExceptions(basePackage, DEFAULT_EXCEPTIONS);
    }

    /**
     * 주어진 기본 패키지 하위에서 Kafka self-consume 금지 규칙을 반환한다.
     *
     * <p>예외 topic 목록은 호출자가 직접 지정한다. 빈 {@link Set}이면 예외 없이 모든 self-consume을 금지한다.</p>
     *
     * @param basePackage     분석 대상 루트 패키지
     * @param exceptionTopics self-consume 예외로 허용할 topic 이름 집합
     * @return Kafka self-consume을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.2.1 Rule 5)
     */
    public static ArchRule forPackageWithExceptions(String basePackage, Set<String> exceptionTopics) {
        return methods()
                .that().areAnnotatedWith(KAFKA_LISTENER_FQN)
                .and(residesInPackage(basePackage))
                .should(new SelfConsumeCondition(basePackage, exceptionTopics))
                .because("900 §5.2.1 Rule 5: 같은 서비스 Kafka self-consume 금지. "
                        + "Modulith event externalization 또는 @TransactionalEventListener 사용.")
                .as(basePackage + " — Kafka self-consume 금지 (NO_SELF_CONSUME)");
    }

    private static DescribedPredicate<JavaMethod> residesInPackage(String basePackage) {
        return new DescribedPredicate<>("resides in " + basePackage) {
            @Override
            public boolean test(JavaMethod method) {
                return method.getOwner().getPackageName().startsWith(basePackage);
            }
        };
    }

    /**
     * {@code @KafkaListener} 메서드의 topic이 같은 패키지 내 {@code KafkaTemplate.send()} 호출
     * 클래스의 {@code static final String} 필드 실제 값과 교집합인지 확인하는 조건.
     *
     * <p>producer 클래스는 consumer 메서드와 같은 import 컨텍스트에 속하므로,
     * {@code check()} 시점에 {@code method.getOwner().getPackage().getClassesInPackageTree()}로
     * import된 전체 클래스를 순회하여 producer topic을 수집한다.</p>
     *
     * <p>classpath에 대상 클래스가 없어 reflection에 실패하는 경우 해당 필드는 건너뛴다.</p>
     */
    private static final class SelfConsumeCondition extends ArchCondition<JavaMethod> {

        private final String basePackage;
        private final Set<String> exceptionTopics;

        SelfConsumeCondition(String basePackage, Set<String> exceptionTopics) {
            super("not self-consume topics produced in the same package");
            this.basePackage = basePackage;
            this.exceptionTopics = new HashSet<>(exceptionTopics);
        }

        @Override
        public void check(JavaMethod method, ConditionEvents events) {
            Set<String> consumerTopics = extractKafkaListenerTopics(method);
            consumerTopics.removeAll(this.exceptionTopics);

            if (consumerTopics.isEmpty()) {
                events.add(SimpleConditionEvent.satisfied(method,
                        "self-consume 없음: 예외 topic만 소비하거나 topic이 없음"));
                return;
            }

            // check() 시점에 import 컨텍스트 내 전체 클래스를 순회하여 producer topic 수집
            Set<String> producerTopics = collectProducerTopics(method.getOwner());

            Set<String> selfConsumed = consumerTopics.stream()
                    .filter(producerTopics::contains)
                    .collect(Collectors.toSet());

            if (selfConsumed.isEmpty()) {
                events.add(SimpleConditionEvent.satisfied(method,
                        "self-consume 없음: consumer topic이 producer topic과 겹치지 않음"));
            } else {
                events.add(SimpleConditionEvent.violated(method,
                        String.format("메서드 %s: @KafkaListener topic %s가 같은 서비스(%s) "
                                        + "KafkaTemplate.send() 호출 클래스의 static final String 값과 일치한다. "
                                        + "Kafka self-consume 위반. 900 §5.2.1 Rule 5 위반. "
                                        + "@TransactionalEventListener 또는 Modulith 사용 권장.",
                                method.getFullName(), selfConsumed, this.basePackage)));
            }
        }

        /**
         * consumer 메서드와 같은 import 컨텍스트에서 basePackage 하위 전체 클래스를 순회하여
         * {@code KafkaTemplate.send()} 를 호출하는 producer 클래스의
         * {@code static final String} 필드 값을 수집한다.
         *
         * <p>consumer의 패키지에서 {@code getParent()}를 재귀 탐색하여 basePackage 레벨의
         * {@link com.tngtech.archunit.core.domain.JavaPackage}를 찾고,
         * {@code getClassesInPackageTree()}로 하위 전체 클래스를 스캔한다.</p>
         *
         * @param consumerOwner consumer 메서드의 소유 클래스 (같은 JavaPackage 컨텍스트)
         * @return 수집된 producer topic 이름 집합
         */
        private Set<String> collectProducerTopics(JavaClass consumerOwner) {
            // basePackage 레벨 JavaPackage를 찾기 위해 패키지 트리를 위로 탐색한다
            com.tngtech.archunit.core.domain.JavaPackage pkg = consumerOwner.getPackage();
            while (pkg != null && !pkg.getName().equals(this.basePackage)) {
                pkg = pkg.getParent().orElse(null);
            }
            if (pkg == null) {
                // basePackage를 찾지 못한 경우 consumer 패키지 트리만 스캔 (fallback)
                pkg = consumerOwner.getPackage();
            }

            return pkg.getClassesInPackageTree().stream()
                    .filter(cls -> cls.getPackageName().startsWith(this.basePackage))
                    .filter(cls -> hasKafkaTemplateSendCall(cls))
                    .flatMap(cls -> cls.getFields().stream())
                    .filter(NoSelfConsume::isStaticFinalStringField)
                    .flatMap(field -> readStaticFinalStringValue(field).stream())
                    .collect(Collectors.toSet());
        }
    }

    /**
     * {@code @KafkaListener} 어노테이션에서 topics 속성 값을 추출한다.
     *
     * @param method 분석 대상 메서드
     * @return 추출된 topic 이름 집합 (가변 Set)
     */
    private static Set<String> extractKafkaListenerTopics(JavaMethod method) {
        Set<String> topics = new HashSet<>();
        Optional<JavaAnnotation<JavaMethod>> annotation = method.getAnnotations().stream()
                .filter(a -> a.getRawType().getFullName().equals(KAFKA_LISTENER_FQN))
                .findFirst();

        annotation.ifPresent(a -> {
            Object topicsAttr = a.get("topics").orElse(null);
            if (topicsAttr instanceof String[]) {
                topics.addAll(Arrays.asList((String[]) topicsAttr));
            } else if (topicsAttr instanceof String) {
                topics.add((String) topicsAttr);
            }
        });

        return topics;
    }

    /**
     * 주어진 클래스가 {@code KafkaTemplate.send()} 를 호출하는지 확인한다.
     *
     * @param cls 분석 대상 클래스
     * @return {@code KafkaTemplate.send()} 호출이 있으면 {@code true}
     */
    private static boolean hasKafkaTemplateSendCall(JavaClass cls) {
        return cls.getMethodCallsFromSelf().stream()
                .anyMatch(NoSelfConsume::isKafkaTemplateSendCall);
    }

    /**
     * 주어진 메서드 호출이 {@code KafkaTemplate.send()} 계열인지 확인한다.
     *
     * <p>FQN 직접 비교와 타입 계층 검사를 모두 수행한다.
     * ArchUnit이 외부 라이브러리 클래스를 부분적으로만 분석하는 경우에도
     * FQN 비교로 감지할 수 있도록 fallback을 제공한다.</p>
     *
     * @param call 분석 대상 메서드 호출
     * @return {@code KafkaTemplate.send()} 호출이면 {@code true}
     */
    private static boolean isKafkaTemplateSendCall(JavaMethodCall call) {
        String methodName = call.getTarget().getName();
        if (!SEND_METHOD.equals(methodName)) {
            return false;
        }
        JavaClass owner = call.getTarget().getOwner();
        // FQN 직접 비교 (외부 라이브러리가 완전히 분석되지 않은 경우 대비)
        if (owner.getFullName().equals(KAFKA_TEMPLATE_FQN)) {
            return true;
        }
        // 타입 계층 검사 (구체 KafkaTemplate 하위 클래스 감지)
        try {
            return owner.isAssignableTo(KAFKA_TEMPLATE_FQN);
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 주어진 필드가 {@code static final String} 타입인지 확인한다.
     *
     * @param field 확인 대상 필드
     * @return {@code static final String} 필드이면 {@code true}
     */
    private static boolean isStaticFinalStringField(JavaField field) {
        return field.getModifiers().contains(JavaModifier.STATIC)
                && field.getModifiers().contains(JavaModifier.FINAL)
                && "java.lang.String".equals(field.getRawType().getFullName());
    }

    /**
     * {@code static final String} 필드의 실제 값을 reflection으로 읽는다.
     *
     * <p>classpath에 대상 클래스가 없거나 접근 불가인 경우 빈 Optional을 반환한다.</p>
     *
     * @param javaField 읽을 대상 필드
     * @return 읽어낸 String 값 (실패 시 빈 Optional)
     */
    private static Optional<String> readStaticFinalStringValue(JavaField javaField) {
        try {
            Field reflectedField = javaField.reflect();
            reflectedField.setAccessible(true);
            Object value = reflectedField.get(null);
            if (value instanceof String) {
                return Optional.of((String) value);
            }
        } catch (IllegalAccessException | ExceptionInInitializerError | NoClassDefFoundError ignored) {
            // classpath 미포함 클래스 또는 reflection 실패 — false negative 허용
        }
        return Optional.empty();
    }
}
