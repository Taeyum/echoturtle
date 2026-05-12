package kr.echoturtle.engagement.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * 레이드 관련 요청 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class RaidRequest {

    private RaidRequest() {}

    /**
     * 레이드 생성 요청 DTO.
     *
     * @param title        레이드 제목 (필수)
     * @param description  레이드 설명
     * @param locationName 장소명
     * @param locationLat  위도
     * @param locationLng  경도
     * @param capacity     정원
     * @param scheduledAt  예정 일시 (필수)
     * @param endAt        종료 일시
     * @since 2026-05-11
     */
    public record Create(
            @NotBlank String title,
            String description,
            String locationName,
            Double locationLat,
            Double locationLng,
            Integer capacity,
            @NotNull OffsetDateTime scheduledAt,
            OffsetDateTime endAt
    ) {}

    /**
     * 레이드 수정 요청 DTO — null 필드는 변경하지 않는다 (Partial Update).
     *
     * @param title        새 제목
     * @param description  새 설명
     * @param locationName 새 장소명
     * @param locationLat  새 위도
     * @param locationLng  새 경도
     * @param capacity     새 정원
     * @param scheduledAt  새 예정 일시
     * @param endAt        새 종료 일시
     * @since 2026-05-11
     */
    public record Update(
            String title,
            String description,
            String locationName,
            Double locationLat,
            Double locationLng,
            Integer capacity,
            OffsetDateTime scheduledAt,
            OffsetDateTime endAt
    ) {}
}
