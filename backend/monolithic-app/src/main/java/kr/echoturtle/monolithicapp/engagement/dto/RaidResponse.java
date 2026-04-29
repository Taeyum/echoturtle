package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 상세/목록 응답 DTO.
 *
 * <p>{@link #from(Raid, int, String)} 정적 팩토리로 {@link Raid} 엔티티와 참여자 수, 주최자 닉네임을 조합한다.</p>
 *
 * @param raidId              레이드 ID
 * @param type                레이드 유형
 * @param status              레이드 상태
 * @param title               제목
 * @param description         설명
 * @param locationName        장소명
 * @param locationLat         위도
 * @param locationLng         경도
 * @param capacity            정원
 * @param currentParticipants 현재 참여자 수
 * @param scheduledAt         예정 일시
 * @param startAt             시작 일시
 * @param endAt               종료 일시
 * @param cancelledAt         취소 일시
 * @param creatorId           생성자 ID
 * @param creatorNickname     생성자 닉네임 (익명화된 경우 null)
 * @since 2026-04-23
 */
public record RaidResponse(
        UUID raidId,
        RaidType type,
        RaidStatus status,
        String title,
        String description,
        String locationName,
        Double locationLat,
        Double locationLng,
        Integer capacity,
        Integer currentParticipants,
        OffsetDateTime scheduledAt,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        OffsetDateTime cancelledAt,
        UUID creatorId,
        String creatorNickname
) {

    /**
     * {@link Raid} 엔티티, 현재 참여자 수, 주최자 닉네임으로 응답 DTO를 생성한다.
     *
     * @param raid                레이드 엔티티
     * @param currentParticipants 현재 활성 참여자 수
     * @param creatorNickname     생성자 닉네임 (익명화된 경우 null)
     * @return 레이드 응답 DTO
     * @since 2026-04-23
     */
    public static RaidResponse from(final Raid raid, final int currentParticipants, final String creatorNickname) {
        return new RaidResponse(
                raid.getId(),
                raid.getRaidType(),
                raid.getStatus(),
                raid.getTitle(),
                raid.getDescription(),
                raid.getLocationName(),
                raid.getLocationLat(),
                raid.getLocationLng(),
                raid.getCapacity(),
                currentParticipants,
                raid.getScheduledAt(),
                raid.getStartAt(),
                raid.getEndAt(),
                raid.getCancelledAt(),
                raid.getCreatorId(),
                creatorNickname
        );
    }
}
