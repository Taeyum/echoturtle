package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.engagement.application.port.in.TrashDetectionStreamQueryPort;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL trash_detection row 를 SSE relay payload 로 변환하는 adapter.
 *
 * <p>본 adapter 는 본 프로젝트의 cross-bounded-context port impl 패턴
 * ({@code RecordPhotoQueryAdapter}, {@code EngagementUserNicknameLookupAdapter} 와 동일) 에 따라
 * iot 가 engagement 의 in-port 를 구현한다. port owner 는 caller(engagement),
 * adapter owner 는 데이터 source(iot) 이며 DDD slice cycle 회피를 위한 표준 구조다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrashDetectionStreamQueryAdapter implements TrashDetectionStreamQueryPort {

    private final TrashDetectionJpaRepository repository;

    @Override
    public Optional<TrashDetectionStreamPayload> findByDetectionId(final UUID detectionId) {
        return this.repository.findStreamPayloadCandidateById(detectionId)
                .map(this::toPayload);
    }

    private TrashDetectionStreamPayload toPayload(final TrashDetectionJpaEntity entity) {
        return new TrashDetectionStreamPayload(
                entity.getRaidId(),
                entity.getId(),
                entity.getClassId(),
                entity.getClassName(),
                entity.getConfidence().doubleValue(),
                entity.getDetectionStatus(),
                entity.getObservedAt(),
                entity.getReceivedAt(),
                entity.getImageUrl()
        );
    }
}
