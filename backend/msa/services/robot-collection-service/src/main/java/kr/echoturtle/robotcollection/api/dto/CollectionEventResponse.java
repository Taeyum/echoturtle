package kr.echoturtle.robotcollection.api.dto;

import kr.echoturtle.robotcollection.domain.CollectionEvent;
import kr.echoturtle.robotcollection.domain.CollectionSource;
import kr.echoturtle.robotcollection.domain.TrashType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 수거 이벤트 단건 조회·생성 응답 DTO.
 *
 * <p>도메인 Entity 가 직접 API 응답으로 노출되지 않도록 변환 계층을 제공한다.
 * {@link #from(CollectionEvent)} 팩토리 메서드를 통해 생성한다.</p>
 *
 * @param id          수거 이벤트 UUID
 * @param raidId      연관 레이드 ID. 레이드 외 수거 시 null
 * @param robotId     수거 로봇 디바이스 ID. CITIZEN_REPORT 시 null
 * @param userId      신고 시민 사용자 ID. ROBOT_AUTO 시 null
 * @param source      수거 출처
 * @param trashType   수거된 쓰레기 유형
 * @param count       수거 개수
 * @param weightG     수거 무게(그램). nullable
 * @param collectedAt 수거 발생 시각 (UTC)
 * @since 2026-05-12
 */
public record CollectionEventResponse(
        UUID id,
        UUID raidId,
        UUID robotId,
        UUID userId,
        CollectionSource source,
        TrashType trashType,
        Integer count,
        Integer weightG,
        OffsetDateTime collectedAt
) {

    /**
     * {@link CollectionEvent} Entity 를 응답 DTO 로 변환한다.
     *
     * @param event 변환할 수거 이벤트 Entity (not null)
     * @return 응답 DTO 인스턴스
     */
    public static CollectionEventResponse from(final CollectionEvent event) {
        return new CollectionEventResponse(
                event.getId(),
                event.getRaidId(),
                event.getRobotId(),
                event.getUserId(),
                event.getSource(),
                event.getTrashType(),
                event.getCount(),
                event.getWeightG(),
                event.getCollectedAt()
        );
    }
}
