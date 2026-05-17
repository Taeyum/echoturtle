package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.RaidActorResolver.RaidActor;
import kr.echoturtle.engagement.domain.ActorState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RaidActorResolver} 단위 테스트.
 *
 * <p>extract/canUpdate 두 공개 메서드의 Happy/Edge/Negative 경로를 검증한다.</p>
 */
@DisplayName("RaidActorResolver 단위 테스트")
class RaidActorResolverTest {

    private final RaidActorResolver resolver = new RaidActorResolver();

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 추출")
    class HappyPath {

        @Test
        @DisplayName("USER 역할 UserAuthentication → RaidActor 정상 추출")
        void extract_userAuthentication_returnsRaidActor() {
            final UUID userId = UUID.randomUUID();
            final UserPrincipal principal = new UserPrincipal(userId, "USER", "REGISTERED", null);
            final Authentication auth = new UserAuthentication(principal);

            final RaidActor actor = resolver.extract(auth);

            assertThat(actor).isNotNull();
            assertThat(actor.creatorId()).isEqualTo(userId);
            assertThat(actor.role()).isEqualTo("USER");
            assertThat(actor.accountState()).isEqualTo(ActorState.REGISTERED);
        }

        @Test
        @DisplayName("ADMIN 역할 UserAuthentication → isAdmin() = true")
        void extract_adminRole_isAdminTrue() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "ADMIN", "REGISTERED", null);
            final Authentication auth = new UserAuthentication(principal);

            final RaidActor actor = resolver.extract(auth);

            assertThat(actor).isNotNull();
            assertThat(actor.isAdmin()).isTrue();
        }

        @Test
        @DisplayName("SUPER_ADMIN 역할 UserAuthentication → isAdmin() = true")
        void extract_superAdminRole_isAdminTrue() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "SUPER_ADMIN", "REGISTERED", null);
            final Authentication auth = new UserAuthentication(principal);

            final RaidActor actor = resolver.extract(auth);

            assertThat(actor).isNotNull();
            assertThat(actor.isAdmin()).isTrue();
        }

        @Test
        @DisplayName("ADMIN 역할 → canUpdate() = true")
        void canUpdate_adminRole_returnsTrue() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "ADMIN", "REGISTERED", null);
            final Authentication auth = new UserAuthentication(principal);

            assertThat(resolver.canUpdate(auth, UUID.randomUUID())).isTrue();
        }

        @Test
        @DisplayName("isOwner — 생성자 UUID 일치 시 true")
        void raidActor_isOwner_matchingCreator_returnsTrue() {
            final UUID userId = UUID.randomUUID();
            final RaidActor actor = new RaidActor(userId, "USER", ActorState.REGISTERED);

            assertThat(actor.isOwner(userId)).isTrue();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("USER 역할 → canUpdate() = false (USER 역할은 canUpdate 거부)")
        void canUpdate_userRole_returnsFalse() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", "REGISTERED", null);
            final Authentication auth = new UserAuthentication(principal);

            assertThat(resolver.canUpdate(auth, UUID.randomUUID())).isFalse();
        }

        @Test
        @DisplayName("GUEST 계정 상태 → ActorState.GUEST 매핑")
        void extract_guestAccountState_mapsToGuestEnum() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", "GUEST", null);
            final Authentication auth = new UserAuthentication(principal);

            final RaidActor actor = resolver.extract(auth);

            assertThat(actor).isNotNull();
            assertThat(actor.accountState()).isEqualTo(ActorState.GUEST);
        }

        @Test
        @DisplayName("null accountState → ActorState.REGISTERED 매핑")
        void extract_nullAccountState_mapsToRegistered() {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", null, null);
            final Authentication auth = new UserAuthentication(principal);

            final RaidActor actor = resolver.extract(auth);

            assertThat(actor).isNotNull();
            assertThat(actor.accountState()).isEqualTo(ActorState.REGISTERED);
        }

        @Test
        @DisplayName("isOwner — UUID 불일치 시 false")
        void raidActor_isOwner_differentCreator_returnsFalse() {
            final RaidActor actor = new RaidActor(UUID.randomUUID(), "USER", ActorState.REGISTERED);

            assertThat(actor.isOwner(UUID.randomUUID())).isFalse();
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 비정상 인증 객체")
    class NegativeCase {

        @Test
        @DisplayName("null Authentication → extract 결과 null")
        void extract_nullAuth_returnsNull() {
            assertThat(resolver.extract(null)).isNull();
        }

        @Test
        @DisplayName("AnonymousAuthentication → extract 결과 null")
        void extract_anonymousAuthentication_returnsNull() {
            final Authentication anonymousAuth = new AnonymousAuthenticationToken(
                    "key", "anonymous", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

            assertThat(resolver.extract(anonymousAuth)).isNull();
        }

        @Test
        @DisplayName("null Authentication → canUpdate false")
        void canUpdate_nullAuth_returnsFalse() {
            assertThat(resolver.canUpdate(null, UUID.randomUUID())).isFalse();
        }
    }
}
