package kr.echoturtle.robotcollection.application.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * engagement-service 가 발행하는 레이드 생성 이벤트 페이로드 — consumer 측 역직렬화 전용 record.
 *
 * <p>engagement-service 의 {@code RaidCreatedEvent} 와 동일한 필드를 가지며,
 * {@code @JsonIgnoreProperties(ignoreUnknown = true)} 로 후방 호환성을 보장한다.
 * engagement-service 의 record 를 직접 import 하지 않아 out-of-package 의존성을 회피한다.</p>
 *
 * @param raidId      생성된 레이드 ID
 * @param raidType    레이드 유형 문자열 (OFFICIAL 또는 CITIZEN)
 * @param creatorId   레이드 생성자 ID
 * @param scheduledAt 예정 시작 일시
 * @param endAt       예정 종료 일시
 * @param occurredAt  이벤트 발생 일시
 * @since 2026-05-16
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RaidCreatedEvent(
        UUID raidId,
        String raidType,
        UUID creatorId,
        OffsetDateTime scheduledAt,
        OffsetDateTime endAt,
        OffsetDateTime occurredAt
) {
}
