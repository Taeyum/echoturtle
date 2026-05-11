package kr.echoturtle.auth.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * user-service 에서 발행하는 사용자 생성 이벤트를 수신하는 Consumer.
 *
 * <p>ArchUnit Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE): ce_source 헤더를 검증하여
 * 신뢰하지 않는 출처의 이벤트를 거부한다.</p>
 *
 * <p>처리 흐름:
 * <ol>
 *   <li>CloudEvents specversion/source 헤더 검증</li>
 *   <li>멱등 처리: processed_events 기반 중복 감지 (향후 구현)</li>
 *   <li>비즈니스 로직 적용</li>
 * </ol>
 * </p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserCreatedConsumer {

    private static final String EXPECTED_CE_SOURCE_PREFIX = "/turtle/user-service";

    private final ObjectMapper objectMapper;

    /**
     * turtle.user-lifecycle.v1 토픽에서 사용자 생성 이벤트를 수신하여 처리한다.
     *
     * <p>ce_source 헤더를 검증하여 user-service 에서 발행한 이벤트만 처리한다.</p>
     *
     * @param payload   Kafka 메시지 페이로드 (JSON)
     * @param ceSource  CloudEvents source 헤더 (null 허용 — 부재 시 거부)
     * @param ceType    CloudEvents type 헤더
     */
    @KafkaListener(
            topics = "turtle.user-lifecycle.v1",
            groupId = "auth-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onUserLifecycleEvent(
            @Payload final String payload,
            @Header(value = "ce_source", required = false) final String ceSource,
            @Header(value = "ce_type", required = false) final String ceType
    ) {
        // Rule 6: ce_source 검증 — 신뢰하지 않는 출처 거부
        if (ceSource == null || !ceSource.startsWith(EXPECTED_CE_SOURCE_PREFIX)) {
            log.warn("[UserCreatedConsumer] ce_source 검증 실패, 거부: ce_source={}", ceSource);
            return;
        }

        if (!"user.created.v1".equals(ceType) && !"user.lifecycle.v1".equals(ceType)) {
            log.debug("[UserCreatedConsumer] 처리 대상 아닌 ce_type, 건너뜀: ce_type={}", ceType);
            return;
        }

        try {
            final JsonNode node = this.objectMapper.readTree(payload);
            final String userId = node.path("data").path("userId").asText(null);
            log.info("[UserCreatedConsumer] 사용자 생성 이벤트 수신: userId={}, ce_type={}", userId, ceType);
            // TODO: Phase B — auth-service 에서 필요한 사용자 캐시 갱신 또는 역할 초기화 로직
        } catch (final Exception e) {
            log.error("[UserCreatedConsumer] 이벤트 처리 실패: payload={}", payload, e);
        }
    }
}
