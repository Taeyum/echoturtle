package kr.echoturtle.engagement.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * 레이드 수정 요청 DTO — 모든 필드가 nullable 인 Partial Update 계약.
 *
 * <p>{@code null} 필드는 변경하지 않는다. {@code scheduledAt < endAt} 조건 검증은
 * {@link #isScheduleWindowValid()} 로 수행하며, 두 필드 중 하나가 {@code null} 이면
 * cross-field 검증을 건너뛴다.</p>
 *
 * @param title       새 제목 (최대 120자)
 * @param description 새 설명 (최대 2000자)
 * @param lat         새 위도 (-90 ~ 90)
 * @param lng         새 경도 (-180 ~ 180)
 * @param capacity    새 정원 (1 ~ 500)
 * @param scheduledAt 새 예정 일시
 * @param endAt       새 종료 일시
 * @since 2026-05-17
 */
public record UpdateRaidRequest(
        @Size(max = 120) String title,
        @Size(max = 2000) String description,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double lng,
        @Min(1) @Max(500) Integer capacity,
        OffsetDateTime scheduledAt,
        OffsetDateTime endAt
) {

    /**
     * {@code scheduledAt < endAt} 시간 순서 제약을 검증한다.
     *
     * <p>둘 중 하나가 {@code null} 이면 검증을 건너뛴다.</p>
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
