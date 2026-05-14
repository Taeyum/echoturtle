package kr.echoturtle.monolithicapp.engagement.dto;

import java.util.List;
import java.util.UUID;

/**
 * 레이드별 쓰레기 유형 집계 응답 DTO.
 *
 * <p>MSA Story 08.02 응답과 byte-level 동일한 필드 구조를 유지한다.</p>
 *
 * @param raidId 레이드 ID
 * @param items  쓰레기 유형별 집계 목록. 수거 기록이 없으면 빈 리스트
 * @since 2026-05-13
 */
public record RaidTrashSummaryResponse(UUID raidId, List<Item> items) {

    /**
     * 쓰레기 유형별 집계 항목.
     *
     * @param trashType 쓰레기 유형 문자열 (예: "PLASTIC")
     * @param count     수거 횟수
     * @since 2026-05-13
     */
    public record Item(String trashType, int count) {
    }
}
