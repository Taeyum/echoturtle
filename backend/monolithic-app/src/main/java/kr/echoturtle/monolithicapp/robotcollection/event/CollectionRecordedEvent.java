package kr.echoturtle.monolithicapp.robotcollection.event;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 수거 이벤트가 DB에 저장된 후 발행하는 인-프로세스 이벤트.
 *
 * <p>{@code ApplicationEventPublisher}로 발행하며, {@link kr.echoturtle.monolithicapp.robotcollection.event.listener.CollectionEventListener}가
 * {@code AFTER_COMMIT} 단계에서 수신하여 히트맵 타일 카운트를 증분(UPSERT)한다.</p>
 *
 * <p>{@code density}는 발행 시점에 단건 수거 기준 초기값({@code LOW})을 사용한다.
 * {@link kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository#upsertIncrementCount}의
 * ON CONFLICT 절은 기존 행의 {@code density}를 갱신하지 않으므로 삽입 시에만 적용된다.</p>
 *
 * @param collectionEventId 수거 이벤트 UUID
 * @param raidId            연관 레이드 ID (레이드 외 수거이면 null 가능)
 * @param tileId            히트맵 타일 식별자 문자열 (예: "14/13754/6215")
 * @param tileLat           타일 중심 위도
 * @param tileLng           타일 중심 경도
 * @param trashType         수거된 쓰레기 유형 문자열 ({@link kr.echoturtle.monolithicapp.robotcollection.domain.TrashType} 열거값)
 * @param tileDay           집계 기준 날짜 (KST)
 * @param density           밀도 등급 문자열 (초기값 LOW)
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
        String density,
        int delta
) {
}
