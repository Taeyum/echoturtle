package kr.echoturtle.monolithicapp.user.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * 사용자 조회 응답 DTO.
 *
 * <p>Issue 03 (User 도메인)에서 본 구현이 추가된다. 현재는 컴파일 stub이다.</p>
 *
 * @param id          사용자 ID
 * @param guestId     게스트 세션 ID (nullable)
 * @param role        사용자 역할 (USER/ADMIN 등, nullable)
 * @param accountState 계정 상태 (ACTIVE/GUEST/PENDING 등, nullable)
 * @param displayName 표시 이름 (nullable)
 * @param promotedAt  게스트→등록 회원 전환 시각 (nullable)
 * @since 2026-04-23
 */
public record UserResponse(
        UUID id,
        UUID guestId,
        String role,
        String accountState,
        String displayName,
        Instant promotedAt
) {}
