package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 기록 응답 DTO.
 *
 * <p>완료된 레이드의 공개 기록을 담는다. photos 필드는 photo-service 연동 전까지 빈 배열이다.</p>
 *
 * @param raidId       레이드 ID
 * @param raidType     레이드 유형
 * @param status       레이드 상태 (항상 COMPLETED)
 * @param title        레이드 제목
 * @param locationName 장소명
 * @param locationLat  위도
 * @param locationLng  경도
 * @param capacity     정원
 * @param scheduledAt  예정 일시
 * @param startAt      시작 일시
 * @param endAt        종료 일시
 * @param creatorId    생성자 ID
 * @param photos       첨부 사진 목록 (photo-service 연동 전 빈 배열)
 * @since 2026-05-11
 */
public record RaidRecordResponse(
        UUID raidId,
        RaidType raidType,
        RaidStatus status,
        String title,
        String locationName,
        Double locationLat,
        Double locationLng,
        Integer capacity,
        OffsetDateTime scheduledAt,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        UUID creatorId,
        List<String> photos
) {
    /**
     * {@link Raid} 도메인 엔티티를 레이드 기록 응답 DTO 로 변환한다.
     *
     * @param raid 완료된 레이드 엔티티
     * @return 레이드 기록 응답 DTO
     * @since 2026-05-11
     */
    public static RaidRecordResponse from(final Raid raid) {
        return new RaidRecordResponse(
                raid.getId(),
                raid.getRaidType(),
                raid.getStatus(),
                raid.getTitle(),
                raid.getLocationName(),
                raid.getLocationLat(),
                raid.getLocationLng(),
                raid.getCapacity(),
                raid.getScheduledAt(),
                raid.getStartAt(),
                raid.getEndAt(),
                raid.getCreatorId(),
                List.of()
        );
    }
}
