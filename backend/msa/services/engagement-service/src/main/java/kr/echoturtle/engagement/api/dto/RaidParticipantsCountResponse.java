package kr.echoturtle.engagement.api.dto;

import java.util.UUID;

/**
 * 레이드 참여자 수 조회 응답 DTO.
 *
 * <p>home-service 의 {@code GET /home/active} composite 응답에서
 * engagement-service downstream 조회 결과로 사용된다.</p>
 *
 * <p>레이드가 존재하지 않아도 {@code count=0} 으로 반환하며 404 를 사용하지 않는다.</p>
 *
 * @param raidId 레이드 ID
 * @param count  활성 참여자 수 (APPLIED + VERIFIED + COMPLETED 합계)
 * @since 2026-05-16
 */
public record RaidParticipantsCountResponse(
        UUID raidId,
        long count
) {}
