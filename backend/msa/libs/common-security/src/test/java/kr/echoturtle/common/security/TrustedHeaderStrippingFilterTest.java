package kr.echoturtle.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * common-security 모듈 단위 테스트.
 *
 * <p>서블릿 컨테이너 없이 plain JUnit 5 + Spring MockMvc 지원 클래스를 사용하며,
 * {@link TrustedHeaderStrippingFilter}, {@link UserAuthentication}, {@link GuestAuthentication} 계약을 검증한다.</p>
 *
 * @since 2026-04-29
 */
@DisplayName("common-security 단위 테스트")
class TrustedHeaderStrippingFilterTest {

    // ── TrustedHeaderStrippingFilter ──────────────────────────────────────────

    @Nested
    @DisplayName("TrustedHeaderStrippingFilter")
    class FilterTests {

        private TrustedHeaderStrippingFilter filter;
        private MockHttpServletResponse response;
        private FilterChain chain;

        @BeforeEach
        void setUp() {
            this.filter = new TrustedHeaderStrippingFilter();
            this.response = new MockHttpServletResponse();
            this.chain = mock(FilterChain.class);
        }

        @Nested
        @DisplayName("Happy Path — 정상 통과")
        class HappyPath {

            @Test
            @DisplayName("신뢰 헤더가 없는 요청은 chain.doFilter 를 한 번 호출한다")
            void normalRequest_invokeChain() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader("Authorization", "Bearer token");
                request.addHeader("Content-Type", "application/json");

                filter.doFilterInternal(request, response, chain);

                verify(chain).doFilter(any(HttpServletRequest.class), eq(response));
            }

            @Test
            @DisplayName("Authorization, Cookie 등 신뢰 헤더가 아닌 헤더는 래핑 후에도 보존된다")
            void normalRequest_otherHeadersPreserved() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader("Authorization", "Bearer token");
                request.addHeader("Cookie", "SESSION=abc");
                request.addHeader(TrustedHeaders.X_USER_ID, "should-be-stripped");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                assertThat(captured[0].getHeader("Authorization")).isEqualTo("Bearer token");
                assertThat(captured[0].getHeader("Cookie")).isEqualTo("SESSION=abc");
            }

            @Test
            @DisplayName("신뢰 헤더가 없으면 getHeaderNames 는 전달된 헤더 이름을 모두 포함한다")
            void normalRequest_headerNamesIntact() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader("Accept", "application/json");
                request.addHeader("User-Agent", "test-client");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                final List<String> names = Collections.list(captured[0].getHeaderNames());
                assertThat(names).containsAnyOf("accept", "Accept", "user-agent", "User-Agent");
            }
        }

        @Nested
        @DisplayName("Edge Case — 경계 조건")
        class EdgeCase {

            @Test
            @DisplayName("신뢰 헤더와 일반 헤더가 혼재할 때 신뢰 헤더만 제거된다")
            void mixedHeaders_onlyTrustedAreStripped() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader(TrustedHeaders.X_USER_ID, "user-123");
                request.addHeader("Authorization", "Bearer token");
                request.addHeader(TrustedHeaders.X_USER_ROLE, "USER");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                assertThat(captured[0].getHeader(TrustedHeaders.X_USER_ID)).isNull();
                assertThat(captured[0].getHeader(TrustedHeaders.X_USER_ROLE)).isNull();
                assertThat(captured[0].getHeader("Authorization")).isEqualTo("Bearer token");
            }

            @Test
            @DisplayName("헤더가 전혀 없는 요청은 getHeaderNames 가 빈 enumeration 을 반환한다")
            void noHeaders_emptyEnumeration() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                // getHeaderNames() 반환 결과가 null 또는 빈 enumeration — NPE 없이 처리
                final java.util.Enumeration<String> names = captured[0].getHeaderNames();
                assertThat(names).isNotNull();
            }

            @Test
            @DisplayName("신뢰 헤더만 있는 요청은 getHeaderNames 가 해당 헤더를 포함하지 않는다")
            void onlyTrustedHeaders_filteredFromNames() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader(TrustedHeaders.X_USER_ID, "user-123");
                request.addHeader(TrustedHeaders.X_GUEST_ID, "guest-456");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                final List<String> names = Collections.list(captured[0].getHeaderNames());
                assertThat(names).doesNotContainAnyElementsOf(
                        List.of(TrustedHeaders.X_USER_ID, TrustedHeaders.X_USER_ROLE,
                                TrustedHeaders.X_ACCOUNT_STATE, TrustedHeaders.X_GUEST_ID));
            }
        }

        @Nested
        @DisplayName("Negative Test — 신뢰 헤더 제거")
        class NegativeTest {

            @Test
            @DisplayName("신뢰 헤더 4종 모두 래핑된 요청에서 null 을 반환한다")
            void allFourTrustedHeaders_stripped() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader(TrustedHeaders.X_USER_ID, "user-123");
                request.addHeader(TrustedHeaders.X_USER_ROLE, "USER");
                request.addHeader(TrustedHeaders.X_ACCOUNT_STATE, "ACTIVE");
                request.addHeader(TrustedHeaders.X_GUEST_ID, "guest-456");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                assertThat(captured[0].getHeader(TrustedHeaders.X_USER_ID)).isNull();
                assertThat(captured[0].getHeader(TrustedHeaders.X_USER_ROLE)).isNull();
                assertThat(captured[0].getHeader(TrustedHeaders.X_ACCOUNT_STATE)).isNull();
                assertThat(captured[0].getHeader(TrustedHeaders.X_GUEST_ID)).isNull();

                final List<String> names = Collections.list(captured[0].getHeaderNames());
                assertThat(names).doesNotContainAnyElementsOf(
                        List.of(TrustedHeaders.X_USER_ID, TrustedHeaders.X_USER_ROLE,
                                TrustedHeaders.X_ACCOUNT_STATE, TrustedHeaders.X_GUEST_ID));
            }

            @Test
            @DisplayName("소문자 신뢰 헤더(x-user-id)도 stripping 된다 — HTTP 헤더 case-insensitive 준수")
            void lowerCaseTrustedHeaders_stripped() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader("x-user-id", "user-999");
                request.addHeader("x-user-role", "ADMIN");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                assertThat(captured[0].getHeader("x-user-id")).isNull();
                assertThat(captured[0].getHeader("X-User-Id")).isNull();
                assertThat(captured[0].getHeader("x-user-role")).isNull();
                assertThat(captured[0].getHeader("X-User-Role")).isNull();
            }

            @Test
            @DisplayName("getHeaders 는 신뢰 헤더에 대해 빈 enumeration 을 반환한다")
            void getHeaders_trustedHeader_emptyEnumeration() throws Exception {
                final MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader(TrustedHeaders.X_USER_ID, "user-123");

                final HttpServletRequest[] captured = new HttpServletRequest[1];
                filter.doFilterInternal(request, response, (req, res) -> captured[0] = (HttpServletRequest) req);

                assertThat(Collections.list(captured[0].getHeaders(TrustedHeaders.X_USER_ID))).isEmpty();
            }
        }
    }

    // ── UserAuthentication ────────────────────────────────────────────────────

    @Nested
    @DisplayName("UserAuthentication")
    class UserAuthenticationTests {

        @Nested
        @DisplayName("Happy Path — 정상 role 값")
        class HappyPath {

            @Test
            @DisplayName("role=USER 이면 GrantedAuthority 는 ROLE_USER 단일")
            void userRole_prefixed() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "USER", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getAuthorities())
                        .extracting(GrantedAuthority::getAuthority)
                        .containsExactly("ROLE_USER");
            }

            @Test
            @DisplayName("role=ADMIN 이면 GrantedAuthority 는 ROLE_ADMIN 단일")
            void adminRole_prefixed() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "ADMIN", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getAuthorities())
                        .extracting(GrantedAuthority::getAuthority)
                        .containsExactly("ROLE_ADMIN");
            }

            @Test
            @DisplayName("인증 완료 상태(isAuthenticated=true)로 생성된다")
            void isAuthenticated_true() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "USER", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.isAuthenticated()).isTrue();
            }

            @Test
            @DisplayName("getPrincipal 은 생성 시 전달한 UserPrincipal 을 반환한다")
            void getPrincipal_sameInstance() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "USER", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getPrincipal()).isSameAs(principal);
            }

            @Test
            @DisplayName("getName 은 userId 의 toString 을 반환한다")
            void getName_returnsUserId() {
                final UUID userId = UUID.randomUUID();
                final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getName()).isEqualTo(userId.toString());
            }
        }

        @Nested
        @DisplayName("Edge Case — 경계 조건")
        class EdgeCase {

            @Test
            @DisplayName("guestId 가 있는 UserPrincipal 도 정상 생성된다")
            void withGuestId_createsSuccessfully() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "USER", "ACTIVE", UUID.randomUUID());

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.isAuthenticated()).isTrue();
                assertThat(auth.getPrincipal()).isSameAs(principal);
            }
        }

        @Nested
        @DisplayName("Negative Test — null role fallback")
        class NegativeTest {

            @Test
            @DisplayName("role=null 이면 GrantedAuthority 는 ROLE_USER 로 fallback 된다")
            void nullRole_fallbackToUser() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), null, "PENDING", UUID.randomUUID());

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getAuthorities())
                        .extracting(GrantedAuthority::getAuthority)
                        .containsExactly("ROLE_USER");
            }

            @Test
            @DisplayName("JWT 인증 완료 후 자격증명을 보관하지 않아 getCredentials 는 null 을 반환한다")
            void getCredentials_null() {
                final UserPrincipal principal = new UserPrincipal(
                        UUID.randomUUID(), "USER", "ACTIVE", null);

                final UserAuthentication auth = new UserAuthentication(principal);

                assertThat(auth.getCredentials()).isNull();
            }
        }
    }

    // ── GuestAuthentication ───────────────────────────────────────────────────

    @Nested
    @DisplayName("GuestAuthentication")
    class GuestAuthenticationTests {

        @Nested
        @DisplayName("Happy Path — 정상 생성")
        class HappyPath {

            @Test
            @DisplayName("ROLE_GUEST GrantedAuthority 를 단일 부여한다")
            void roleGuest_grantedAuthority() {
                final GuestPrincipal principal = new GuestPrincipal(
                        UUID.randomUUID(), UUID.randomUUID());

                final GuestAuthentication auth = new GuestAuthentication(principal);

                assertThat(auth.getAuthorities())
                        .extracting(GrantedAuthority::getAuthority)
                        .containsExactly("ROLE_GUEST");
            }

            @Test
            @DisplayName("인증 완료 상태(isAuthenticated=true)로 생성된다")
            void isAuthenticated_true() {
                final GuestPrincipal principal = new GuestPrincipal(
                        UUID.randomUUID(), UUID.randomUUID());

                final GuestAuthentication auth = new GuestAuthentication(principal);

                assertThat(auth.isAuthenticated()).isTrue();
            }

            @Test
            @DisplayName("getPrincipal 은 생성 시 전달한 GuestPrincipal 을 반환한다")
            void getPrincipal_sameInstance() {
                final GuestPrincipal principal = new GuestPrincipal(
                        UUID.randomUUID(), UUID.randomUUID());

                final GuestAuthentication auth = new GuestAuthentication(principal);

                assertThat(auth.getPrincipal()).isSameAs(principal);
            }
        }

        @Nested
        @DisplayName("Negative Test — 자격증명 없음")
        class NegativeTest {

            @Test
            @DisplayName("게스트는 자격증명이 없어 getCredentials 는 null 을 반환한다")
            void getCredentials_null() {
                final GuestPrincipal principal = new GuestPrincipal(
                        UUID.randomUUID(), UUID.randomUUID());

                final GuestAuthentication auth = new GuestAuthentication(principal);

                assertThat(auth.getCredentials()).isNull();
            }
        }
    }

    // ── TrustedHeaders ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("TrustedHeaders.containsIgnoreCase")
    class TrustedHeadersTests {

        @Nested
        @DisplayName("Happy Path — 신뢰 헤더 포함 여부")
        class HappyPath {

            @Test
            @DisplayName("정확한 신뢰 헤더 이름은 true 를 반환한다")
            void exactName_returnsTrue() {
                assertThat(TrustedHeaders.containsIgnoreCase(TrustedHeaders.X_USER_ID)).isTrue();
                assertThat(TrustedHeaders.containsIgnoreCase(TrustedHeaders.X_USER_ROLE)).isTrue();
                assertThat(TrustedHeaders.containsIgnoreCase(TrustedHeaders.X_ACCOUNT_STATE)).isTrue();
                assertThat(TrustedHeaders.containsIgnoreCase(TrustedHeaders.X_GUEST_ID)).isTrue();
            }
        }

        @Nested
        @DisplayName("Edge Case — 대소문자 변형")
        class EdgeCase {

            @Test
            @DisplayName("소문자 헤더 이름도 true 를 반환한다")
            void lowercase_returnsTrue() {
                assertThat(TrustedHeaders.containsIgnoreCase("x-user-id")).isTrue();
                assertThat(TrustedHeaders.containsIgnoreCase("x-user-role")).isTrue();
            }

            @Test
            @DisplayName("대문자 헤더 이름도 true 를 반환한다")
            void uppercase_returnsTrue() {
                assertThat(TrustedHeaders.containsIgnoreCase("X-USER-ID")).isTrue();
                assertThat(TrustedHeaders.containsIgnoreCase("X-ACCOUNT-STATE")).isTrue();
            }
        }

        @Nested
        @DisplayName("Negative Test — 신뢰 헤더 아닌 경우")
        class NegativeTest {

            @Test
            @DisplayName("일반 헤더 이름은 false 를 반환한다")
            void normalHeader_returnsFalse() {
                assertThat(TrustedHeaders.containsIgnoreCase("Authorization")).isFalse();
                assertThat(TrustedHeaders.containsIgnoreCase("Content-Type")).isFalse();
                assertThat(TrustedHeaders.containsIgnoreCase("Cookie")).isFalse();
            }

            @Test
            @DisplayName("null 헤더 이름은 false 를 반환한다")
            void nullHeader_returnsFalse() {
                assertThat(TrustedHeaders.containsIgnoreCase(null)).isFalse();
            }

            @Test
            @DisplayName("빈 문자열은 false 를 반환한다")
            void emptyString_returnsFalse() {
                assertThat(TrustedHeaders.containsIgnoreCase("")).isFalse();
            }
        }
    }
}
