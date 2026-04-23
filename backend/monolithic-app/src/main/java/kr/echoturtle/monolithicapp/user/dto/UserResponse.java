package kr.echoturtle.monolithicapp.user.dto;

import java.util.UUID;

/**
 * 사용자 조회 응답 DTO.
 *
 * <p>Issue 03 (User 도메인)에서 본 구현이 추가된다. 현재는 컴파일 stub이다.</p>
 *
 * @param id      사용자 ID
 * @param guestId 게스트 세션 ID (nullable)
 * @since 2026-04-23
 */
public record UserResponse(UUID id, UUID guestId) {}
