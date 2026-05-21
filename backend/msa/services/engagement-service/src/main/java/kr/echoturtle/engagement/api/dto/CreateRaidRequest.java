package kr.echoturtle.engagement.api.dto;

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
 * 레이드 생성 요청 DTO — monolithic-app {@code CreateRaidRequest} contract 정합.
 *
 * <p>frontend 는 monolithic schema (`locationName / locationLat / locationLng`) 로
 * 송신하므로 필드명을 그대로 유지해야 한다. {@code scheduledAt < endAt} 조건은
 * {@link #isScheduleWindowValid()} 로 검증한다. 두 필드 중 하나가 {@code null} 이면
 * 단일 필드 검증이 우선하므로 cross-field 검증은 수행하지 않는다.</p>
 *
 * @param title        레이드 제목 (필수, 최대 120자)
 * @param description  레이드 설명 (최대 2000자)
 * @param locationName 장소명 (최대 120자)
 * @param locationLat  위도 (-90 ~ 90)
 * @param locationLng  경도 (-180 ~ 180)
 * @param capacity     정원 (1 ~ 500)
 * @param scheduledAt  예정 일시 (필수, 미래 시각)
 * @param endAt        종료 일시 (미래 시각)
 * @since 2026-05-17
 */
public record CreateRaidRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 2000) String description,
        @Size(max = 120) String locationName,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double locationLat,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double locationLng,
        @Min(1) @Max(500) Integer capacity,
        @NotNull @Future OffsetDateTime scheduledAt,
        @Future OffsetDateTime endAt
) {

    /**
     * {@code scheduledAt < endAt} 시간 순서 제약을 검증한다.
     *
     * <p>둘 중 하나가 {@code null} 이면 검증을 건너뛴다 — 개별 필드 제약이 먼저 적용된다.</p>
     *
     * @return 시간 순서가 올바르면 {@code true}
     */
    public boolean isScheduleWindowValid() {
        if (this.scheduledAt == null || this.endAt == null) {
            return true;
        }
        return this.endAt.isAfter(this.scheduledAt);
    }
}
