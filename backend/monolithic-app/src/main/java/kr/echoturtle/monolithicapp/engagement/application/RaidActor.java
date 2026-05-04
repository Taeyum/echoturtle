package kr.echoturtle.monolithicapp.engagement.application;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

/**
 * 레이드 관리 정책 평가에 필요한 인증 actor context.
 *
 * <p>Spring Security {@code Authentication}을 application service 로 직접 전달하지 않기 위해
 * controller adapter 에서 변환한 내부 value object다. roles 는 항상 불변 복사본으로 보관한다.</p>
 *
 * @param userId 사용자 ID (non-null, non-guest 보장)
 * @param roles  부여된 Spring Security authority 문자열 집합 (예: {@code ROLE_RAID_MANAGER})
 * @param guest  게스트 여부
 * @since 2026-04-30
 */
public record RaidActor(UUID userId, Set<String> roles, boolean guest) {

    /**
     * roles 를 불변 복사본으로 정규화한다.
     *
     * @param userId 사용자 ID
     * @param roles  authority 문자열 집합 (null 허용 — 빈 Set 으로 대체)
     * @param guest  게스트 여부
     */
    public RaidActor {
        roles = Set.copyOf(roles == null ? Set.of() : roles);
    }

    /**
     * 주어진 role 이름 중 하나라도 보유하고 있는지 확인한다.
     *
     * @param roleNames 확인할 role 이름 배열 (예: {@code "ROLE_ADMIN"})
     * @return 하나 이상 보유 시 true
     */
    public boolean hasAnyRole(final String... roleNames) {
        return Arrays.stream(roleNames).anyMatch(this.roles::contains);
    }
}
