package kr.echoturtle.user.application.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 관리자 전용 사용자 목록 페이지 응답 DTO.
 *
 * <p>민감 필드(password, refreshToken 등)는 포함하지 않는다.
 * 페이지 메타 정보({@code page}, {@code size}, {@code totalElements}, {@code totalPages})를
 * 함께 반환하여 클라이언트가 추가 페이지 요청 여부를 판단할 수 있게 한다.</p>
 *
 * @param entries       사용자 목록
 * @param page          현재 페이지 번호 (0-based)
 * @param size          페이지 크기
 * @param totalElements 전체 사용자 수
 * @param totalPages    전체 페이지 수
 * @since 2026-05-18
 */
public record UserAdminListResponse(
        List<Entry> entries,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    /**
     * 사용자 목록의 개별 항목 DTO.
     *
     * @param userId    사용자 ID
     * @param email     이메일 (익명화된 사용자는 null)
     * @param nickname  닉네임 (익명화된 사용자는 null)
     * @param role      권한 (GUEST 상태는 null)
     * @param status    계정 상태 (GUEST | REGISTERED)
     * @param createdAt 생성 시각
     */
    public record Entry(
            UUID userId,
            String email,
            String nickname,
            String role,
            String status,
            OffsetDateTime createdAt
    ) {}
}
