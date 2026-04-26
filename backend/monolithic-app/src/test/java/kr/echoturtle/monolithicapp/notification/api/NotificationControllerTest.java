package kr.echoturtle.monolithicapp.notification.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link NotificationController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * {@code @WithMockUser}로 인증을 우회하여 stub 엔드포인트 4종의 응답 스키마를 검증한다.</p>
 *
 * @since 2026-04-27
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

    @Nested
    @DisplayName("GET /api/v1/notifications/unread-count")
    class UnreadCount {

        @Test
        @WithMockUser
        @DisplayName("unreadCount 엔드포인트는 count 0을 반환한다")
        void unreadCount_엔드포인트는_count_0을_반환한다() throws Exception {
            mockMvc.perform(get("/api/v1/notifications/unread-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(0));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/notifications")
    class NotificationList {

        @Test
        @WithMockUser
        @DisplayName("notificationList 엔드포인트는 빈 목록을 반환한다")
        void notificationList_엔드포인트는_빈_목록을_반환한다() throws Exception {
            mockMvc.perform(get("/api/v1/notifications")
                            .param("page", "1")
                            .param("size", "20"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.items.length()").value(0))
                    .andExpect(jsonPath("$.totalCount").value(0))
                    .andExpect(jsonPath("$.page").value(1))
                    .andExpect(jsonPath("$.size").value(20))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/notifications/{notificationId}/read")
    class MarkAsRead {

        @Test
        @WithMockUser
        @DisplayName("read 엔드포인트는 success true를 반환한다")
        void read_엔드포인트는_success_true를_반환한다() throws Exception {
            mockMvc.perform(patch("/api/v1/notifications/abc123/read").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/notifications/read-all")
    class MarkAllAsRead {

        @Test
        @WithMockUser
        @DisplayName("readAll 엔드포인트는 success true를 반환한다")
        void readAll_엔드포인트는_success_true를_반환한다() throws Exception {
            mockMvc.perform(post("/api/v1/notifications/read-all").with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }
}
