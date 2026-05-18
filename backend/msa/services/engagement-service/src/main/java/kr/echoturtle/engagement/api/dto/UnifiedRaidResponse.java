package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 통합 응답 DTO.
 *
 * <p>monolithic-app 의 17 필드 응답 계약을 MSA 에서 답습한다.
 * {@code creatorNickname}, {@code currentParticipants}, {@code expired} 를 포함하여
 * 클라이언트가 단일 응답 타입으로 레이드 정보를 처리할 수 있도록 한다.</p>
 *
 * @param raidId               레이드 ID
 * @param type                 레이드 유형
 * @param status               현재 상태
 * @param title                제목
 * @param description          설명
 * @param locationName         장소명
 * @param locationLat          위도
 * @param locationLng          경도
 * @param capacity             정원
 * @param currentParticipants  현재 참여자 수
 * @param scheduledAt          예정 일시
 * @param startAt              시작 일시
 * @param endAt                종료 일시
 * @param cancelledAt          취소 일시
 * @param creatorId            생성자 ID
 * @param creatorNickname      생성자 닉네임 (사용자 서비스 조회 결과, 미조회 시 null)
 * @param expired              만료 여부
 * @since 2026-05-17
 */
public record UnifiedRaidResponse(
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
        String creatorNickname,
        boolean expired
) {

    /**
     * {@link Raid} 도메인 엔티티와 보조 정보를 조합하여 통합 응답 DTO 를 생성한다.
     *
     * @param raid                레이드 엔티티
     * @param currentParticipants 현재 참여자 수
     * @param creatorNickname     생성자 닉네임 (미조회 시 null 허용)
     * @param now                 만료 판정 기준 시각
     * @return 통합 레이드 응답 DTO
     */
    public static UnifiedRaidResponse from(
            final Raid raid,
            final int currentParticipants,
            final String creatorNickname,
            final OffsetDateTime now) {
        return new UnifiedRaidResponse(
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
                creatorNickname,
                raid.isExpiredAt(now)
        );
    }
}
