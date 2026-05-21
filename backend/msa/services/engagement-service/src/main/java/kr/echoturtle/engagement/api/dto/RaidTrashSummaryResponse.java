package kr.echoturtle.engagement.api.dto;

import java.util.List;
import java.util.UUID;

/**
 * 레이드 쓰레기 종류 집계 응답 DTO.
 *
 * <p>raidId 와 종류별 집계 항목 목록을 담는다.
 * 집계 행이 없는 경우 items 는 빈 리스트로 반환된다.</p>
 *
 * @param raidId 레이드 ID
 * @param items  쓰레기 종류별 집계 항목 목록
 * @since 2026-05-13
 */
public record RaidTrashSummaryResponse(UUID raidId, List<Item> items) {

    /**
     * 쓰레기 종류별 집계 항목.
     *
     * @param trashType 쓰레기 종류 문자열
     * @param count     수거 카운트
     * @since 2026-05-13
     */
    public record Item(String trashType, int count) {}
}
