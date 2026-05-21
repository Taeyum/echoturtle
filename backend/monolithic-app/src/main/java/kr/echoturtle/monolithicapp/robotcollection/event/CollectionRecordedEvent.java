package kr.echoturtle.monolithicapp.robotcollection.event;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 수거 이벤트가 DB에 저장된 후 발행하는 인-프로세스 이벤트.
 *
 * <p>{@code ApplicationEventPublisher}로 발행하며, {@link kr.echoturtle.monolithicapp.robotcollection.event.listener.CollectionEventListener}가
 * {@code AFTER_COMMIT} 단계에서 수신하여 히트맵 타일 카운트를 증분(UPSERT)한다.</p>
 *
 * <p>density 산정은 {@link kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository#upsertIncrementCount}의
 * SQL CASE 식이 전담한다. INSERT 절과 ON CONFLICT DO UPDATE 절 모두 {@code :delta}(또는 갱신 후 count)를
 * 기준으로 밀도를 자동 산정하므로 이벤트에서 density를 별도로 전달하지 않는다.</p>
 *
 * @param collectionEventId 수거 이벤트 UUID
 * @param raidId            연관 레이드 ID (레이드 외 수거이면 null 가능)
 * @param tileId            히트맵 타일 식별자 문자열 (예: "14/13754/6215")
 * @param tileLat           타일 중심 위도
 * @param tileLng           타일 중심 경도
 * @param trashType         수거된 쓰레기 유형 문자열 ({@link kr.echoturtle.monolithicapp.robotcollection.domain.TrashType} 열거값)
 * @param tileDay           집계 기준 날짜 (KST)
 * @param delta             히트맵 카운트 증가량 (수거 이벤트의 count 필드)
 * @since 2026-04-24
 */
public record CollectionRecordedEvent(
        UUID collectionEventId,
        UUID raidId,
        String tileId,
        double tileLat,
        double tileLng,
        String trashType,
        LocalDate tileDay,
        int delta
) {
}
