package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 활성 레이드 단건 조회 응답 DTO.
 *
 * <p>home-service 의 {@code GET /home/active} composite 응답에서
 * engagement-service downstream 조회 결과로 사용된다.</p>
 *
 * @param raidId   레이드 ID
 * @param raidType 레이드 유형
 * @param title    레이드 제목
 * @param location 레이드 장소 정보
 * @param capacity 정원
 * @param startAt  실제 시작 일시
 * @param endAt    종료 일시
 * @since 2026-05-16
 */
public record ActiveRaidResponse(
        UUID raidId,
        RaidType raidType,
        String title,
        Location location,
        Integer capacity,
        OffsetDateTime startAt,
        OffsetDateTime endAt
) {

    /**
     * 레이드 장소 정보.
     *
     * @param name 장소명
     * @param lat  위도
     * @param lng  경도
     * @since 2026-05-16
     */
    public record Location(
            String name,
            Double lat,
            Double lng
    ) {}

    /**
     * {@link Raid} 도메인 엔티티를 활성 레이드 응답 DTO 로 변환한다.
     *
     * @param raid 활성 상태 레이드 엔티티
     * @return ActiveRaidResponse DTO
     * @since 2026-05-16
     */
    public static ActiveRaidResponse from(final Raid raid) {
        return new ActiveRaidResponse(
                raid.getId(),
                raid.getRaidType(),
                raid.getTitle(),
                new Location(raid.getLocationName(), raid.getLocationLat(), raid.getLocationLng()),
                raid.getCapacity(),
                raid.getStartAt(),
                raid.getEndAt()
        );
    }
}
