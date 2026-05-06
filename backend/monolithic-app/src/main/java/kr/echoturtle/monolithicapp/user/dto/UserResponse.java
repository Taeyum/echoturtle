package kr.echoturtle.monolithicapp.user.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자 조회 응답 DTO.
 *
 * <p>내부 도메인 간 통신(auth ↔ user) 및 외부 API 응답에 모두 사용된다.
 * auth 도메인의 {@link kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse}도 이 레코드를 포함한다.</p>
 *
 * @param id            사용자 ID (UUIDv7)
 * @param accountState  계정 상태 문자열 (GUEST/REGISTERED)
 * @param role          사용자 역할 문자열 (USER/ADMIN/SUPER_ADMIN, GUEST이면 null)
 * @param guestId       게스트 세션 ID (GUEST이면 not null, REGISTERED이면 null)
 * @param email         이메일 주소 (REGISTERED이면 not null, 익명화 후 null)
 * @param nickname      닉네임 (nullable)
 * @param profileImageUrl 프로필 이미지 URL 또는 data URL (nullable)
 * @param promotedAt    게스트→등록 회원 전환 시각 (REGISTERED이면 not null)
 * @param anonymizedAt  익명화(탈퇴) 시각 (nullable)
 * @param lastActiveAt  마지막 활동 시각
 * @param createdAt     계정 생성 시각
 * @since 2026-04-23
 */
public record UserResponse(
        UUID id,
        String accountState,
        String role,
        UUID guestId,
        String email,
        String nickname,
        String profileImageUrl,
        Instant promotedAt,
        Instant anonymizedAt,
        Instant lastActiveAt,
        OffsetDateTime createdAt
) {}
