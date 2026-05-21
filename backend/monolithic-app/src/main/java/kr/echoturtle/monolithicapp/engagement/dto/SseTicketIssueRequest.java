package kr.echoturtle.monolithicapp.engagement.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * SSE ticket 발급 요청 DTO.
 *
 * @param raidId 구독 대상 raid ID (null 불가)
 * @since 2026-05
 */
public record SseTicketIssueRequest(@NotNull UUID raidId) {
}
