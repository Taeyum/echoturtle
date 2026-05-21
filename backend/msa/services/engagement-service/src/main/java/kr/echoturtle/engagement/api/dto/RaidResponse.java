package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 응답 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class RaidResponse {

    private RaidResponse() {}

    /**
     * 레이드 단건 응답 DTO.
     *
     * @param raidId              레이드 ID
     * @param raidType            레이드 유형
     * @param status              현재 상태
     * @param title               제목
     * @param description         설명
     * @param locationName        장소명
     * @param locationLat         위도
     * @param locationLng         경도
     * @param capacity            정원
     * @param currentParticipants 현재 활성 참여자 수 (APPLIED + VERIFIED + COMPLETED 합산)
     * @param scheduledAt         예정 일시
     * @param startAt             시작 일시
     * @param endAt               종료 일시
     * @param creatorId           생성자 ID
     * @param createdAt           생성 일시
     * @param updatedAt           수정 일시
     * @since 2026-05-11
     */
    public record Detail(
            UUID raidId,
            RaidType raidType,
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
            UUID creatorId,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        /**
         * {@link Raid} 도메인 엔티티를 응답 DTO 로 변환한다 — 참여자 수 0 fallback.
         *
         * <p>주로 write/생성 직후 응답에서 사용한다. 활성 참여자 수가 정확히 필요한 read endpoint
         * 는 {@link #from(Raid, int)} 를 사용한다.</p>
         *
         * @param raid 레이드 엔티티
         * @return Detail DTO ({@code currentParticipants=0})
         * @since 2026-05-11
         */
        public static Detail from(final Raid raid) {
            return from(raid, 0);
        }

        /**
         * {@link Raid} 도메인 엔티티와 활성 참여자 수를 조합하여 응답 DTO 를 생성한다.
         *
         * @param raid                레이드 엔티티
         * @param currentParticipants 현재 활성 참여자 수
         * @return Detail DTO
         * @since 2026-05-19
         */
        public static Detail from(final Raid raid, final int currentParticipants) {
            return new Detail(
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
                    raid.getCreatedAt(),
                    raid.getUpdatedAt()
            );
        }
    }

    /**
     * 레이드 목록 아이템 응답 DTO.
     *
     * @param raidId      레이드 ID
     * @param raidType    레이드 유형
     * @param status      현재 상태
     * @param title       제목
     * @param capacity    정원
     * @param scheduledAt 예정 일시
     * @param creatorId   생성자 ID
     * @since 2026-05-11
     */
    public record Summary(
            UUID raidId,
            RaidType raidType,
            RaidStatus status,
            String title,
            Integer capacity,
            OffsetDateTime scheduledAt,
            UUID creatorId
    ) {
        /**
         * {@link Raid} 도메인 엔티티를 요약 응답 DTO 로 변환한다.
         *
         * @param raid 레이드 엔티티
         * @return Summary DTO
         * @since 2026-05-11
         */
        public static Summary from(final Raid raid) {
            return new Summary(
                    raid.getId(),
                    raid.getRaidType(),
                    raid.getStatus(),
                    raid.getTitle(),
                    raid.getCapacity(),
                    raid.getScheduledAt(),
                    raid.getCreatorId()
            );
        }
    }

    public record Card(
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
        public static Card from(
                final Raid raid,
                final int currentParticipants,
                final String creatorNickname,
                final OffsetDateTime now) {
            return new Card(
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
}
