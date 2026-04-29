package kr.echoturtle.monolithicapp.engagement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * 시민 레이드 수정 요청 DTO.
 *
 * <p>모든 필드가 선택 사항 — null인 필드는 기존 값을 유지한다 (Partial Update).</p>
 *
 * @param title       새 제목 (최대 120자)
 * @param description 새 설명 (최대 2000자)
 * @param locationName 새 장소명 (최대 120자)
 * @param locationLat  새 위도 (-90 ~ 90)
 * @param locationLng  새 경도 (-180 ~ 180)
 * @param capacity    새 정원 (1 ~ 500)
 * @param scheduledAt 새 예정 일시 (미래 일시)
 * @param endAt       새 종료 예정 일시 (미래 일시)
 * @since 2026-04-23
 */
public record UpdateRaidRequest(
        @Size(max = 120) String title,
        @Size(max = 2000) String description,
        @Size(max = 120) String locationName,
        @DecimalMin("-90") @DecimalMax("90") Double locationLat,
        @DecimalMin("-180") @DecimalMax("180") Double locationLng,
        @Min(1) @Max(500) Integer capacity,
        @Future OffsetDateTime scheduledAt,
        @Future OffsetDateTime endAt
) {
}
