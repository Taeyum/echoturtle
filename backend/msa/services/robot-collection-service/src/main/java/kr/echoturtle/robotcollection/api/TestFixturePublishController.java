package kr.echoturtle.robotcollection.api;

import jakarta.validation.Valid;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.robotcollection.api.dto.PublishRecordedRequest;
import kr.echoturtle.robotcollection.infrastructure.kafka.CollectionRecordedFixturePublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 수거 기록 이벤트 발행 테스트 픽스처 컨트롤러.
 *
 * <p>local 프로파일 + {@code robot-collection.test-fixture.enabled=true} 조건에서만 활성화된다.
 * Gateway routes 외부 경로({@code /internal/test-fixture/**})를 사용하여 외부 노출을 차단한다.</p>
 *
 * <p>robot device 의 {@code turtle.collection.recorded.v1} 자동 발행 경로를 우회하여
 * .http Phase C/D trash-summary count 검증을 지원하는 local-only 유틸리티이다.</p>
 *
 * <p><b>보안 3중 격리</b>:
 * <ol>
 *   <li>{@code @Profile("local")} — dev/prod 프로파일에서 Bean 미생성</li>
 *   <li>{@code @ConditionalOnProperty} — flag 비활성화 시 Bean 미생성</li>
 *   <li>경로 {@code /internal/test-fixture/**} — Gateway 라우트 외부이므로 외부 노출 차단</li>
 * </ol>
 * </p>
 *
 * @since 2026-05-14
 */
@Slf4j
@RestController
@RequestMapping("/internal/test-fixture")
@RequiredArgsConstructor
@Profile("local")
@ConditionalOnProperty(name = "robot-collection.test-fixture.enabled", havingValue = "true")
public class TestFixturePublishController {

    private final CollectionRecordedFixturePublisher fixturePublisher;

    /**
     * {@code turtle.collection.recorded.v1} 토픽에 수거 기록 이벤트를 직접 발행한다.
     *
     * <p>발행에 사용한 {@link CloudEventEnvelope} 객체를 반환한다 — {@code @RestController} 의
     * {@code @ResponseBody} 처리로 Jackson 이 application/json 으로 직렬화하므로 .http 시나리오의
     * {@code response.body.data} 접근이 정상 동작한다.</p>
     *
     * <p>robot device 의 실제 MQTT → Kafka 경로를 우회하는 local 개발 전용 유틸리티이다.</p>
     *
     * @param request 발행 요청 DTO (not null, Bean Validation 적용)
     * @return 200 OK + 발행된 CloudEvents 봉투 (application/json)
     * @since 2026-05-14
     */
    @PostMapping("/collections/publish-recorded")
    public ResponseEntity<CloudEventEnvelope> publishRecorded(@Valid @RequestBody final PublishRecordedRequest request) {
        log.info("test-fixture 발행 요청 — raidId={}, deviceId={}, trashType={}",
                request.raidId(), request.deviceId(), request.trashType());

        final CloudEventEnvelope envelope = this.fixturePublisher.publishDirect(
                request.raidId(),
                request.deviceId(),
                request.trashType().name(),
                1,
                request.recordedAt()
        );

        return ResponseEntity.ok(envelope);
    }
}
