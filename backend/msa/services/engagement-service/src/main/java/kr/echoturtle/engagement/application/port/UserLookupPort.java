package kr.echoturtle.engagement.application.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 사용자 요약 정보 조회 Port.
 *
 * <p>engagement 도메인이 user-service 의 구현 세부 사항에 의존하지 않도록 격리한다.
 * adapter 는 user-service {@code POST /api/v1/internal/users/summary/batch} 를 통해
 * 배치 조회를 수행하여 N+1 호출을 방지한다.</p>
 *
 * @since 2026-05-17
 */
public interface UserLookupPort {

    /**
     * 사용자 ID 목록으로 요약 정보를 일괄 조회한다.
     *
     * <p>user-service 가 응답 불능이면 {@link UserLookupResult.UpstreamDown} 을 반환한다.
     * 존재하지 않는 ID 는 결과 Map 에서 제외된다.</p>
     *
     * @param userIds 조회할 사용자 ID 목록 (null 불가, 빈 목록 허용)
     * @return Sealed 결과 — {@link UserLookupResult.Ok} 또는 {@link UserLookupResult.UpstreamDown}
     */
    UserLookupResult findAllByIds(List<UUID> userIds);

    /**
     * 사용자 요약 뷰.
     *
     * <p>user-service 의 {@code BatchUserSummaryResponse.UserSummary} 와 동일한 4 필드 계약을 따른다.</p>
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param role         역할 (GUEST 이면 null)
     * @param nickname     닉네임 (익명화 또는 미설정이면 null)
     * @since 2026-05-17
     */
    record UserSummaryView(
            UUID id,
            String accountState,
            String role,
            String nickname
    ) {}

    /**
     * user-service 조회 결과를 나타내는 Sealed 타입.
     *
     * @since 2026-05-17
     */
    sealed interface UserLookupResult permits UserLookupResult.Ok, UserLookupResult.UpstreamDown {

        /**
         * 조회 성공 결과.
         *
         * @param summaries ID → 요약 맵 (존재하지 않는 ID 는 포함되지 않음)
         */
        record Ok(Map<UUID, UserSummaryView> summaries) implements UserLookupResult {}

        /**
         * user-service 응답 불능 상태.
         *
         * @param cause 장애 원인 (null 허용)
         */
        record UpstreamDown(Throwable cause) implements UserLookupResult {}
    }
}
