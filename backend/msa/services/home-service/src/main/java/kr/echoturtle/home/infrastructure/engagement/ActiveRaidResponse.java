package kr.echoturtle.home.infrastructure.engagement;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * engagement-service {@code GET /api/v1/raids/active} 응답 DTO.
 *
 * <p>engagement-service 의 {@code ActiveRaidResponse} contract 를 그대로 공유한다.
 * home-service 는 이 DTO 를 통해 활성 공식 레이드 단건 정보를 수신한다.</p>
 *
 * @param raidId   레이드 UUID
 * @param raidType 레이드 유형 (예: OFFICIAL)
 * @param title    레이드 제목
 * @param location 레이드 장소 정보
 * @param capacity 정원
 * @param startAt  실제 시작 일시
 * @param endAt    종료 일시
 * @since 2026-05-18
 */
public record ActiveRaidResponse(
        UUID raidId,
        String raidType,
        String title,
        Location location,
        Integer capacity,
        OffsetDateTime startAt,
        OffsetDateTime endAt
) {

    /**
     * 레이드 장소 정보.
     *
     * @param name 장소명 (없으면 null)
     * @param lat  위도 (WGS84)
     * @param lng  경도 (WGS84)
     * @since 2026-05-18
     */
    public record Location(String name, Double lat, Double lng) {
    }
}
