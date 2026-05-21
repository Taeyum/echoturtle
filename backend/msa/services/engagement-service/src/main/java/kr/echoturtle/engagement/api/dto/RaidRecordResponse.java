package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.ParticipationStatus;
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
 * @param raidId               레이드 ID
 * @param raidType             레이드 유형
 * @param status               레이드 상태 (항상 COMPLETED)
 * @param title                레이드 제목
 * @param description          레이드 설명
 * @param locationName         장소명
 * @param locationLat          위도
 * @param locationLng          경도
 * @param capacity             정원
 * @param currentParticipants  활성 참여자 수 (APPLIED + VERIFIED + COMPLETED)
 * @param scheduledAt          예정 일시
 * @param startAt              시작 일시
 * @param endAt                종료 일시
 * @param creatorId            생성자 ID
 * @param participants         참여자 목록 (활성 상태 + nickname 부착)
 * @param photos               첨부 사진 목록 (photo-service 연동 전 빈 배열)
 * @since 2026-05-11
 */
public record RaidRecordResponse(
        UUID raidId,
        RaidType raidType,
        RaidStatus status,
        String title,
        String description,
        String locationName,
        Double locationLat,
        Double locationLng,
        Integer capacity,
        int currentParticipants,
        OffsetDateTime scheduledAt,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        UUID creatorId,
        List<Participant> participants,
        List<String> photos
) {
    /**
     * 참여자 요약 record.
     *
     * <p>FE 의 {@code RawRaidResponse.participants} 구조와 정합된다.
     * user-service 응답 불능 시 {@code user.nickname} 은 null 일 수 있다.</p>
     *
     * @param participationId        참여 ID
     * @param raidId                 레이드 ID
     * @param userId                 사용자 ID
     * @param user                   user-service 에서 조회한 사용자 요약
     * @param actorStateAtCreation   참여 생성 시점의 actor state (GUEST/REGISTERED)
     * @param status                 참여 상태 (APPLIED/VERIFIED/COMPLETED)
     * @param verifiedAt             QR 인증 일시 (nullable)
     * @since 2026-05-20
     */
    public record Participant(
            UUID participationId,
            UUID raidId,
            UUID userId,
            UserSummary user,
            ActorState actorStateAtCreation,
            ParticipationStatus status,
            OffsetDateTime verifiedAt
    ) {}

    /**
     * 사용자 요약 record — user-service 의 BatchUserSummaryResponse 와 동일한 4 필드 계약.
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 (GUEST/REGISTERED)
     * @param role         권한 역할
     * @param nickname     닉네임 (user-service 응답 불능 시 null)
     * @since 2026-05-20
     */
    public record UserSummary(
            UUID id,
            String accountState,
            String role,
            String nickname
    ) {}

    /**
     * {@link Raid} 도메인 엔티티와 활성 참여자 수 + 참여자 목록을 조합하여 응답 DTO 를 생성한다.
     *
     * @param raid                완료된 레이드 엔티티
     * @param currentParticipants 활성 참여자 수
     * @param participants        참여자 목록
     * @return 레이드 기록 응답 DTO
     * @since 2026-05-20
     */
    public static RaidRecordResponse from(
            final Raid raid,
            final int currentParticipants,
            final List<Participant> participants) {
        return new RaidRecordResponse(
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
                raid.getCreatorId(),
                participants,
                List.of()
        );
    }
}
