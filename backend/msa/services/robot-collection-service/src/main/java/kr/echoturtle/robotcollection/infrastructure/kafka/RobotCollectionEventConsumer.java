package kr.echoturtle.robotcollection.infrastructure.kafka;

import kr.echoturtle.common.event.TurtleTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * 수거 이벤트 Kafka Consumer — 외부 서비스 이벤트를 수신하여 처리한다.
 *
 * <p>수신 토픽:
 * <ul>
 *   <li>{@code turtle.trash.detected.v1} — 로봇 쓰레기 감지 이벤트 (embedded-service 발행)</li>
 *   <li>{@code turtle.participation.verified.v1} — 레이드 참여 인증 이벤트 (engagement-service 발행)</li>
 *   <li>{@code turtle.robot.status.v1} — 로봇 상태 보고 이벤트 (embedded-service 발행)</li>
 * </ul>
 * </p>
 *
 * <p><b>ce_source 검증</b>: 모든 Consumer 메서드는 {@code @Header(name = "ce_source", required = false)}
 * 파라미터를 선언한다. ce_source 헤더가 없는 메시지는 warn 로그 후 skip 한다.
 * 자기 자신이 발행한 이벤트(source = {@link RobotCollectionEventPublisher#CE_SOURCE})도 skip 한다
 * (NO_SELF_CONSUME 방지).
 * ArchUnit Rule 5 (NO_SELF_CONSUME), Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 를 충족한다.</p>
 *
 * <p><b>멱등성</b>: 현재 버전에서는 CloudEvent {@code id} 기반 멱등 처리를 위한
 * {@code processed_events} 테이블이 미구현이다. at-least-once 보장 소비자는 Consumer 구현 완료 후
 * 별도 이슈에서 idempotency 테이블을 추가한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RobotCollectionEventConsumer {

    /**
     * 쓰레기 감지 이벤트를 수신하여 처리한다.
     *
     * <p>ce_source 헤더가 없는 메시지는 warn 로그 후 skip 한다.
     * ce_source 가 자기 자신({@link RobotCollectionEventPublisher#CE_SOURCE})이면 skip 한다.</p>
     *
     * @param payload   이벤트 페이로드 JSON 문자열
     * @param ceSource  CloudEvents ce_source 헤더 값. 헤더 부재 시 null
     * @since 2026-05-12
     */
    @KafkaListener(
            topics = TurtleTopics.TRASH_DETECTED_V1,
            groupId = "robot-collection-service"
    )
    public void onTrashDetected(
            @Payload final String payload,
            @Header(name = "ce_source", required = false) final String ceSource) {
        if (ceSource == null) {
            log.warn("ce_source 헤더 없는 메시지 수신 — skip: topic={}", TurtleTopics.TRASH_DETECTED_V1);
            return;
        }
        if (isSelfEvent(ceSource)) {
            log.debug("ce_source 자기 자신 — skip (NO_SELF_CONSUME): topic={}, source={}",
                    TurtleTopics.TRASH_DETECTED_V1, ceSource);
            return;
        }
        log.info("쓰레기 감지 이벤트 수신 — source={}, payload={}", ceSource, payload);
        // TODO: 쓰레기 감지 이벤트 처리 로직 구현 (수거 이벤트 자동 생성 등)
    }

    /**
     * 레이드 참여 인증 이벤트를 수신하여 처리한다.
     *
     * <p>ce_source 헤더가 없는 메시지는 warn 로그 후 skip 한다.
     * ce_source 가 자기 자신({@link RobotCollectionEventPublisher#CE_SOURCE})이면 skip 한다.</p>
     *
     * @param payload   이벤트 페이로드 JSON 문자열
     * @param ceSource  CloudEvents ce_source 헤더 값. 헤더 부재 시 null
     * @since 2026-05-12
     */
    @KafkaListener(
            topics = TurtleTopics.PARTICIPATION_VERIFIED_V1,
            groupId = "robot-collection-service"
    )
    public void onParticipationVerified(
            @Payload final String payload,
            @Header(name = "ce_source", required = false) final String ceSource) {
        if (ceSource == null) {
            log.warn("ce_source 헤더 없는 메시지 수신 — skip: topic={}", TurtleTopics.PARTICIPATION_VERIFIED_V1);
            return;
        }
        if (isSelfEvent(ceSource)) {
            log.debug("ce_source 자기 자신 — skip (NO_SELF_CONSUME): topic={}, source={}",
                    TurtleTopics.PARTICIPATION_VERIFIED_V1, ceSource);
            return;
        }
        log.info("레이드 참여 인증 이벤트 수신 — source={}, payload={}", ceSource, payload);
        // TODO: 참여 인증 이벤트 처리 로직 구현 (레이드 수거 집계 갱신 등)
    }

    /**
     * 로봇 상태 보고 이벤트를 수신하여 처리한다.
     *
     * <p>ce_source 헤더가 없는 메시지는 warn 로그 후 skip 한다.
     * ce_source 가 자기 자신({@link RobotCollectionEventPublisher#CE_SOURCE})이면 skip 한다.</p>
     *
     * @param payload   이벤트 페이로드 JSON 문자열
     * @param ceSource  CloudEvents ce_source 헤더 값. 헤더 부재 시 null
     * @since 2026-05-12
     */
    @KafkaListener(
            topics = TurtleTopics.ROBOT_STATUS_V1,
            groupId = "robot-collection-service"
    )
    public void onRobotStatus(
            @Payload final String payload,
            @Header(name = "ce_source", required = false) final String ceSource) {
        if (ceSource == null) {
            log.warn("ce_source 헤더 없는 메시지 수신 — skip: topic={}", TurtleTopics.ROBOT_STATUS_V1);
            return;
        }
        if (isSelfEvent(ceSource)) {
            log.debug("ce_source 자기 자신 — skip (NO_SELF_CONSUME): topic={}, source={}",
                    TurtleTopics.ROBOT_STATUS_V1, ceSource);
            return;
        }
        log.info("로봇 상태 보고 이벤트 수신 — source={}, payload={}", ceSource, payload);
        // TODO: 로봇 상태 이벤트 처리 로직 구현 (수거 가능 상태 갱신 등)
    }

    /**
     * 이벤트 source 가 자기 자신인지 확인한다.
     *
     * <p>자기 자신이 발행한 이벤트를 수신하면 Kafka self-consume 루프가 발생할 수 있으므로 skip 한다.</p>
     *
     * @param ceSource CloudEvents ce_source 헤더 값
     * @return 자기 자신 source 이면 {@code true}
     */
    private static boolean isSelfEvent(final String ceSource) {
        return RobotCollectionEventPublisher.CE_SOURCE.equals(ceSource);
    }
}
