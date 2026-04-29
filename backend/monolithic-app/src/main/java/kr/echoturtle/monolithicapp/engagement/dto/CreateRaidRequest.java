package kr.echoturtle.monolithicapp.engagement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * 시민 레이드 생성 요청 DTO.
 *
 * @param title       제목 (필수, 최대 120자)
 * @param description 설명 (최대 2000자)
 * @param locationName 장소명 (최대 120자)
 * @param locationLat  위도 (-90 ~ 90)
 * @param locationLng  경도 (-180 ~ 180)
 * @param capacity    정원 (1 ~ 500)
 * @param scheduledAt 예정 일시 (필수, 미래 일시)
 * @param endAt       종료 예정 일시 (필수, 미래 일시)
 * @since 2026-04-23
 */
public record CreateRaidRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 2000) String description,
        @Size(max = 120) String locationName,
        @DecimalMin("-90") @DecimalMax("90") Double locationLat,
        @DecimalMin("-180") @DecimalMax("180") Double locationLng,
        @Min(1) @Max(500) Integer capacity,
        @NotNull @Future OffsetDateTime scheduledAt,
        @NotNull @Future OffsetDateTime endAt
) {
}
