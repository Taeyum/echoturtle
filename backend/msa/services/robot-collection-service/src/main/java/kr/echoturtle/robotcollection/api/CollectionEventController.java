package kr.echoturtle.robotcollection.api;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonErrorCode;
import kr.echoturtle.robotcollection.api.dto.CollectionEventResponse;
import kr.echoturtle.robotcollection.application.CollectionEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 수거 이벤트 REST API 컨트롤러.
 *
 * <p>로봇 자동 수거 단건 조회를 제공한다. 쓰기 endpoint 는 IoT 측 robot-device-service →
 * Kafka consumer 경로로만 수신하므로 본 service 가 외부에 HTTP write endpoint 를 노출하지 않는다.
 * 예외 처리는 common-web GlobalExceptionHandler 가 자동 적용하여 RFC 9457 ProblemDetail 형식으로 응답한다.</p>
 *
 * @since 2026-05-12
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CollectionEventController {

    private final CollectionEventService collectionEventService;

    /**
     * 수거 이벤트를 단건 조회한다.
     *
     * <p>존재하지 않는 ID 조회 시 404 ProblemDetail 로 응답한다.</p>
     *
     * @param id 수거 이벤트 UUID
     * @return 수거 이벤트 응답 (200 OK)
     * @since 2026-05-12
     */
    @GetMapping("/collections/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<CollectionEventResponse> getCollectionEvent(
            @PathVariable final UUID id) {
        return this.collectionEventService.findById(id)
                .map(CollectionEventResponse::from)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    }
}
