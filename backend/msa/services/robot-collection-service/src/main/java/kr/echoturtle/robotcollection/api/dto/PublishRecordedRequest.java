package kr.echoturtle.robotcollection.api.dto;

import jakarta.validation.constraints.NotNull;
import kr.echoturtle.robotcollection.domain.TrashType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 수거 기록 이벤트 발행 픽스처 요청 DTO.
 *
 * <p>{@code POST /internal/test-fixture/collections/publish-recorded} 에서
 * {@code turtle.collection.recorded.v1} 토픽 발행을 트리거할 때 사용한다.
 * local 프로파일 전용이며 운영 환경에는 존재하지 않는다.</p>
 *
 * @param raidId      연관 레이드 UUID. 레이드 외 수거 시 null 허용
 * @param deviceId    로봇 디바이스 UUID (not null)
 * @param x           경도 (longitude). null 허용
 * @param y           위도 (latitude). null 허용
 * @param trashType   쓰레기 유형 (not null)
 * @param recordedAt  수거 발생 시각 (not null)
 * @since 2026-05-14
 */
public record PublishRecordedRequest(
        UUID raidId,
        @NotNull UUID deviceId,
        Double x,
        Double y,
        @NotNull TrashType trashType,
        @NotNull OffsetDateTime recordedAt
) {
}
