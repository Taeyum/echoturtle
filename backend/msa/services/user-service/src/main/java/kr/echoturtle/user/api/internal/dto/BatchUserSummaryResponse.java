package kr.echoturtle.user.api.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * 사용자 요약 일괄 조회 응답 DTO.
 *
 * <p>요청 ID 중 존재하는 사용자만 {@code summaries} 에 포함된다.
 * 응답 순서는 ID 순서를 보장하지 않는다.</p>
 *
 * @param summaries 사용자 요약 목록 (없으면 빈 목록)
 * @since 2026-05-17
 */
public record BatchUserSummaryResponse(
        List<UserSummary> summaries
) {

    /**
     * 단일 사용자 요약 DTO.
     *
     * <p>engagement-service 가 레이드 참여자/생성자 정보를 조합할 때 사용하는
     * 최소 필드 집합이다.</p>
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param role         사용자 역할 (GUEST 이면 null)
     * @param nickname     닉네임 (익명화 또는 미설정이면 null)
     * @since 2026-05-17
     */
    public record UserSummary(
            UUID id,
            String accountState,
            String role,
            String nickname
    ) {}
}
