package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.domain.ActorState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

/**
 * 인증 컨텍스트에서 레이드 액터 정보를 추출하는 컴포넌트.
 *
 * <p>Gateway 가 주입한 trusted header 기반 {@link UserAuthentication} 을 분해하여
 * {@link RaidActor} 로 변환한다. SpEL {@code @PreAuthorize} 표현식에서 {@code @raidActorResolver}
 * 빈 이름으로 직접 호출할 수 있다.</p>
 *
 * <p>인증 정보가 {@link UserAuthentication} 이 아니거나 principal 이 {@link UserPrincipal} 이 아닌
 * 경우 {@code false} 를 반환하여 안전하게 거부한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component("raidActorResolver")
public class RaidActorResolver {

    /**
     * 인증된 비게스트 사용자인지 확인한다.
     *
     * <p>SSE ticket 발급처럼 Guest principal은 허용하지 않고 USER 이상만 허용하는 경우에 사용한다.
     * {@link UserAuthentication} 이고 principal이 {@link UserPrincipal}인 경우에만 {@code true}를 반환한다.</p>
     *
     * @param authentication 현재 SecurityContext의 Authentication 객체
     * @return 인증된 비게스트 사용자이면 {@code true}
     * @since 2026-05
     */
    public boolean isAuthenticatedNonGuest(final Authentication authentication) {
        return this.extract(authentication) != null;
    }

    /**
     * 레이드 수정 권한을 확인한다.
     *
     * <p>다음 조건 중 하나를 만족하면 {@code true} 를 반환한다.
     * <ul>
     *   <li>레이드 생성자({@link RaidActor#creatorId()})와 인증 사용자가 동일하다.</li>
     *   <li>인증 사용자의 역할이 {@code ADMIN} 또는 {@code SUPER_ADMIN} 이다.</li>
     * </ul>
     * 인증 정보 추출에 실패하면 {@code false} 를 반환하여 안전하게 거부한다.</p>
     *
     * <p>실제 레이드 DB 조회는 수행하지 않는다 — 레이드 소유자 검증은 service 계층에서 수행한다.
     * 본 메서드는 역할 기반 빠른 사전 거부(pre-deny)에 집중한다.</p>
     *
     * @param authentication 현재 SecurityContext 의 Authentication 객체
     * @param raidId         수정 대상 레이드 ID (현재 미사용 — 향후 세부 권한 확장 용)
     * @return 수정 권한이 있으면 {@code true}
     * @since 2026-05-17
     */
    public boolean canUpdate(final Authentication authentication, final UUID raidId) {
        final RaidActor actor = this.extract(authentication);
        if (actor == null) {
            return false;
        }
        return actor.isAdmin();
    }

    /**
     * Authentication 에서 {@link RaidActor} 를 추출한다.
     *
     * <p>{@link UserAuthentication} 이 아닌 경우 {@code null} 을 반환한다.</p>
     *
     * @param authentication SecurityContext 의 Authentication 객체 (null 허용)
     * @return 추출된 {@link RaidActor}, 변환 불가 시 {@code null}
     * @since 2026-05-17
     */
    public RaidActor extract(final Authentication authentication) {
        if (!(authentication instanceof UserAuthentication)) {
            return null;
        }
        final Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserPrincipal userPrincipal)) {
            return null;
        }
        return new RaidActor(
                userPrincipal.userId(),
                userPrincipal.role(),
                ActorState.fromAccountState(userPrincipal.accountState())
        );
    }

    /**
     * 레이드 액터 — 인증된 사용자의 레이드 관련 컨텍스트.
     *
     * <p>생성자 UUID, 역할 문자열, 계정 상태를 포함하여 권한 판단에 필요한 최소한의 정보를 제공한다.</p>
     *
     * @param creatorId    사용자 UUID
     * @param role         역할 (USER | ADMIN | SUPER_ADMIN | GUEST)
     * @param accountState 계정 상태 (REGISTERED | GUEST)
     * @since 2026-05-17
     */
    public record RaidActor(
            UUID creatorId,
            String role,
            ActorState accountState
    ) {

        /**
         * 관리자 역할 여부를 확인한다.
         *
         * @return {@code role} 이 {@code ADMIN} 또는 {@code SUPER_ADMIN} 이면 {@code true}
         */
        public boolean isAdmin() {
            return "ADMIN".equalsIgnoreCase(this.role)
                    || "SUPER_ADMIN".equalsIgnoreCase(this.role);
        }

        /**
         * 레이드 소유자 여부를 확인한다.
         *
         * @param raidCreatorId 레이드의 생성자 UUID
         * @return 인증 사용자와 레이드 생성자가 동일하면 {@code true}
         */
        public boolean isOwner(final UUID raidCreatorId) {
            Objects.requireNonNull(raidCreatorId, "raidCreatorId must not be null");
            return this.creatorId.equals(raidCreatorId);
        }
    }
}
