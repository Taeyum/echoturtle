package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
import kr.echoturtle.monolithicapp.user.dto.UserSearchResponse;

import java.util.UUID;

/**
 * 관리자 전용 사용자 관리 서비스 인터페이스.
 *
 * <p>모든 메서드는 호출 전에 {@link AdminAuthorizationGuard#requireCurrentSuperAdmin} 으로
 * requester 의 DB 현재 role 을 검증해야 한다.</p>
 *
 * @since 2026-04-30
 */
public interface UserAdminService {

    /**
     * 이메일로 등록 사용자를 단건 검색한다.
     *
     * <p>관리자 API 이므로 requester 의 DB 현재 role 을 먼저 재검증한다.
     * 이메일은 대소문자를 구분하지 않고 조회하며, 익명화 또는 비등록 사용자는
     * 검색 대상에서 제외한다.</p>
     *
     * @param requesterId 요청자 사용자 ID (SUPER_ADMIN 여부를 DB 에서 재검증)
     * @param email       검색할 이메일
     * @return 검색된 사용자 역할 정보
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException requesterId 가 현재 SUPER_ADMIN 이 아니면 COMMON_001
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 검색 대상이 없으면 USER_001
     * @since 2026-05-01
     */
    UserSearchResponse searchByEmail(UUID requesterId, String email);

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * <p>역할 변경은 PostgreSQL advisory transaction lock 으로 직렬화된다.
     * SUPER_ADMIN 을 강등할 때 활성 SUPER_ADMIN 이 1명뿐이면 거부된다.</p>
     *
     * @param requesterId 요청자 사용자 ID (SUPER_ADMIN 여부를 DB 에서 재검증)
     * @param targetId    역할을 변경할 대상 사용자 ID
     * @param newRole     변경할 새 역할
     * @return 변경 결과 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException requesterId 가 현재 SUPER_ADMIN 이 아니면 COMMON_001
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException requesterId == targetId 이면 ADMIN_USER_001
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException targetId 가 존재하지 않으면 ADMIN_USER_006 (NOT_FOUND)
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException target 이 익명화된 사용자이면 ADMIN_USER_004
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException target 이 GUEST 또는 비등록 사용자이면 ADMIN_USER_002
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException newRole 이 현재 role 과 동일하면 ADMIN_USER_003
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 마지막 SUPER_ADMIN 을 강등하려 하면 ADMIN_USER_005
     * @since 2026-04-30
     */
    RoleChangeResponse changeRole(UUID requesterId, UUID targetId, String newRole);

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * <p>애플리케이션 내부 또는 테스트에서 이미 파싱된 role 을 전달할 때 사용한다.</p>
     *
     * @param requesterId 요청자 사용자 ID (SUPER_ADMIN 여부를 DB 에서 재검증)
     * @param targetId    역할을 변경할 대상 사용자 ID
     * @param newRole     변경할 새 역할
     * @return 변경 결과 응답
     * @since 2026-05-01
     */
    RoleChangeResponse changeRole(UUID requesterId, UUID targetId, UserRole newRole);
}
