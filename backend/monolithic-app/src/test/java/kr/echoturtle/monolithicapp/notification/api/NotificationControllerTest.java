package kr.echoturtle.monolithicapp.notification.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.application.dto.MarkAllReadResult;
import kr.echoturtle.monolithicapp.notification.application.dto.MarkReadResult;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPage;
import kr.echoturtle.monolithicapp.notification.application.dto.UnreadCountView;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;
import kr.echoturtle.monolithicapp.notification.application.port.RateLimiterPort;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import kr.echoturtle.monolithicapp.notification.application.exception.RateLimitedException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link NotificationController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * 서비스는 {@link MockitoBean}으로 대체하여 컨트롤러 레이어만 검증한다.</p>
 *
 * @since 2026-04-28
 */
@WebMvcTest(
        controllers = NotificationController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationQueryService notificationQueryService;

    @MockitoBean
    private RateLimiterPort rateLimiterPort;

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UserPrincipal PRINCIPAL = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);

    private static UsernamePasswordAuthenticationToken principalAuth() {
        return new UsernamePasswordAuthenticationToken(
                PRINCIPAL,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Nested
    @DisplayName("GET /api/v1/notifications")
    class ListNotifications {

        @Test
        @DisplayName("첫 페이지 조회 시 cursor 응답 필드를 반환한다")
        void 첫_페이지_조회_시_cursor_응답_필드를_반환한다() throws Exception {
            // Given
            final NotificationPage page = new NotificationPage(List.of(), null, false);
            given(notificationQueryService.list(any(UUID.class), any(), isNull(), anyInt()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/notifications")
                            .with(authentication(principalAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.hasMore").value(false));
        }

        @Test
        @DisplayName("filter=archived와 같이 허용되지 않는 filter 값이면 400을 반환한다")
        void 허용되지_않는_filter_값이면_400을_반환한다() throws Exception {
            // When & Then
            mockMvc.perform(get("/api/v1/notifications")
                            .with(authentication(principalAuth()))
                            .param("filter", "archived"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("size=0이면 서비스 예외가 400으로 변환된다")
        void size_0이면_400을_반환한다() throws Exception {
            // Given
            given(notificationQueryService.list(any(), any(), any(), anyInt()))
                    .willThrow(new InvalidNotificationQueryParameterException("size는 1~100 사이여야 합니다"));

            // When & Then
            mockMvc.perform(get("/api/v1/notifications")
                            .with(authentication(principalAuth()))
                            .param("size", "0"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("size=101이면 서비스 예외가 400으로 변환된다")
        void size_101이면_400을_반환한다() throws Exception {
            // Given
            given(notificationQueryService.list(any(), any(), any(), anyInt()))
                    .willThrow(new InvalidNotificationQueryParameterException("size는 1~100 사이여야 합니다"));

            // When & Then
            mockMvc.perform(get("/api/v1/notifications")
                            .with(authentication(principalAuth()))
                            .param("size", "101"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/notifications/unread-count")
    class UnreadCount {

        @Test
        @DisplayName("count 필드를 반환한다")
        void count_필드를_반환한다() throws Exception {
            // Given
            given(notificationQueryService.unreadCount(any(UUID.class)))
                    .willReturn(new UnreadCountView(5L));

            // When & Then
            mockMvc.perform(get("/api/v1/notifications/unread-count")
                            .with(authentication(principalAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(5));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/notifications/{notificationId}/read")
    class MarkAsRead {

        @Test
        @DisplayName("읽음 처리 결과의 notificationId와 alreadyRead를 반환한다")
        void 읽음_처리_결과를_반환한다() throws Exception {
            // Given
            final UUID notificationId = UUID.randomUUID();
            given(notificationQueryService.markRead(any(UUID.class), any(UUID.class), any(Clock.class)))
                    .willReturn(new MarkReadResult(notificationId, false));

            // When & Then
            mockMvc.perform(post("/api/v1/notifications/{id}/read", notificationId)
                            .with(authentication(principalAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.notificationId").value(notificationId.toString()))
                    .andExpect(jsonPath("$.alreadyRead").value(false));
        }

        @Test
        @DisplayName("이미 읽은 알림이면 alreadyRead=true를 반환한다")
        void 이미_읽은_알림이면_alreadyRead_true를_반환한다() throws Exception {
            // Given
            final UUID notificationId = UUID.randomUUID();
            given(notificationQueryService.markRead(any(UUID.class), any(UUID.class), any(Clock.class)))
                    .willReturn(new MarkReadResult(notificationId, true));

            // When & Then
            mockMvc.perform(post("/api/v1/notifications/{id}/read", notificationId)
                            .with(authentication(principalAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.alreadyRead").value(true));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/notifications/read-all")
    class MarkAllAsRead {

        @Test
        @DisplayName("갱신된 알림 수를 반환한다")
        void 갱신된_알림_수를_반환한다() throws Exception {
            // Given
            given(notificationQueryService.markAllRead(any(UUID.class), any(Clock.class)))
                    .willReturn(new MarkAllReadResult(3));

            // When & Then
            mockMvc.perform(post("/api/v1/notifications/read-all")
                            .with(authentication(principalAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.updated").value(3));
        }

        @Test
        @DisplayName("모두 읽은 상태에서 재호출하면 updated=0을 반환한다")
        void 모두_읽은_상태에서_재호출하면_updated_0을_반환한다() throws Exception {
            // Given
            given(notificationQueryService.markAllRead(any(UUID.class), any(Clock.class)))
                    .willReturn(new MarkAllReadResult(0));

            // When & Then
            mockMvc.perform(post("/api/v1/notifications/read-all")
                            .with(authentication(principalAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.updated").value(0));
        }

        @Test
        @DisplayName("빈도 제한 초과 시 429와 Retry-After 헤더를 반환한다")
        void 빈도_제한_초과_시_429와_Retry_After_헤더를_반환한다() throws Exception {
            // Given
            willThrow(new RateLimitedException(42))
                    .given(rateLimiterPort)
                    .check(any(UUID.class), any(), anyInt(), anyInt());

            // When & Then
            mockMvc.perform(post("/api/v1/notifications/read-all")
                            .with(authentication(principalAuth()))
                            .with(csrf()))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After", "42"));
        }
    }

    @Nested
    @DisplayName("Stub 흔적 제거 검증")
    class StubRemoved {

        @Test
        @DisplayName("응답에 totalCount, page, hasNext 필드가 없다")
        void 응답에_stub_필드가_없다() throws Exception {
            // Given
            final NotificationPage page = new NotificationPage(List.of(), null, false);
            given(notificationQueryService.list(any(), any(), any(), anyInt())).willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/notifications")
                            .with(authentication(principalAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalCount").doesNotExist())
                    .andExpect(jsonPath("$.page").doesNotExist())
                    .andExpect(jsonPath("$.hasNext").doesNotExist());
        }
    }
}
