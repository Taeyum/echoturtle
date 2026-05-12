package kr.echoturtle.monolithicapp.engagement.application.port.in;

import kr.echoturtle.monolithicapp.engagement.dto.SseTicketResponse;

import java.util.UUID;

/**
 * SSE ticket 발급 Inbound Port.
 *
 * <p>EventSource 제약상 JWT Bearer 헤더 전달이 불가하므로 SSE 연결 전
 * 단기 1회용 ticket을 발급하여 query string 인증을 위임한다.</p>
 *
 * @since 2026-05
 */
public interface IssueSseTicketUseCase {

    /**
     * 인증된 사용자에게 SSE 구독용 ticket을 발급한다.
     *
     * @param userId 인증 사용자 ID (null 불가)
     * @param raidId 구독 대상 raid ID (null 불가)
     * @return 발급된 ticket 문자열과 만료 시각을 포함하는 응답
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     */
    SseTicketResponse issue(UUID userId, UUID raidId);
}
