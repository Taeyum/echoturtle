package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.AuthenticatedActor;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.RaidActor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * SecurityContext 의 {@link Authentication}을 engagement application layer 내부 actor context 로 변환한다.
 *
 * <p>controller adapter 경계에서 Spring Security 타입을 {@link RaidActor}로 변환함으로써
 * application service 가 framework 타입에 의존하지 않도록 한다.
 * 게스트 principal 또는 인증 미완료 시 {@link AccessDeniedException}을 던져 SpEL 이전에 차단한다.</p>
 *
 * <p>SpEL 전용 인증 가드 {@link #isAuthenticatedNonGuest(Authentication)}는
 * {@link kr.echoturtle.monolithicapp.engagement.application.RaidAuthorization} 에서
 * 이 클래스로 이동하여 컨트롤러 어댑터 계층 외부로 Spring Security 의존이 유출되지 않도록 한다.</p>
 *
 * @since 2026-04-30
 */
@Component("raidActorResolver")
public class RaidActorResolver {

    /**
     * SpEL 전용 — 인증된 사용자이면서 Guest principal 이 아닌지 확인한다.
     *
     * <p>{@code @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")}
     * 형태로 컨트롤러에 부착한다. DB 를 조회하지 않으므로 SpEL 평가가 별도 트랜잭션 컨텍스트를
     * 열지 않는다.</p>
     *
     * @param authentication SecurityContext 의 Authentication (null 허용)
     * @return 인증 완료 + {@link UserPrincipal} + userId 비-null 인 경우 true
     * @since 2026-05-03
     */
    public boolean isAuthenticatedNonGuest(final Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (!(authentication.getPrincipal() instanceof UserPrincipal up)) {
            return false;
        }
        return up.userId() != null;
    }

    /**
     * Authentication 을 {@link RaidActor}로 변환한다.
     *
     * <p>미인증, 비지원 principal 타입, 게스트 principal 은 모두 {@link AccessDeniedException}으로 차단한다.
     * 이 메서드는 {@code @PreAuthorize} 통과 후 호출되므로 도달 시 최소 인증 완료 상태가 보장된다.</p>
     *
     * @param authentication SecurityContext 의 Authentication
     * @return 변환된 {@link RaidActor} (guest=false 보장)
     * @throws AccessDeniedException 미인증, GuestPrincipal, 비지원 principal 타입
     * @since 2026-04-30
     */
    public RaidActor resolve(final Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("인증 정보가 없습니다.");
        }
        if (!(authentication.getPrincipal() instanceof AuthenticatedActor actor)) {
            throw new AccessDeniedException("지원하지 않는 principal 타입입니다.");
        }
        return switch (actor) {
            case UserPrincipal up -> new RaidActor(
                    up.userId(),
                    authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .collect(Collectors.toUnmodifiableSet()),
                    false
            );
            case GuestPrincipal ignored -> throw new AccessDeniedException("게스트는 레이드 관리 권한이 없습니다.");
        };
    }
}
