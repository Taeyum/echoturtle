package kr.echoturtle.user.api.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryRequest;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse.UserSummary;
import kr.echoturtle.user.application.UserClaimService;
import kr.echoturtle.user.application.UserInternalBatchSummaryService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserInternalController} POST /internal/users/summary/batch 슬라이스 테스트.
 *
 * <p>Happy / Edge / Negative 케이스와 X-Turtle-Internal-Service 헤더 인증을 검증한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(UserInternalController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@DisplayName("UserInternalController batch summary 슬라이스 테스트")
class UserInternalBatchSummarySliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    UserQueryService userQueryService;

    @MockitoBean
    UserInternalBatchSummaryService batchSummaryService;

    @MockitoBean
    UserClaimService userClaimService;

    private static final String ENDPOINT = "/internal/users/summary/batch";
    private static final String INTERNAL_HEADER = "X-Turtle-Internal-Service";

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("X-Turtle-Internal-Service 헤더 + 존재하는 userIds → 200 + summaries 목록 반환")
        void happyPath_validRequest_returns200WithSummaries() throws Exception {
            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of(id1, id2));
            BatchUserSummaryResponse response = new BatchUserSummaryResponse(List.of(
                    new UserSummary(id1, "REGISTERED", "USER", "닉네임1"),
                    new UserSummary(id2, "REGISTERED", "ADMIN", "닉네임2")
            ));
            when(batchSummaryService.findBatch(anyList())).thenReturn(response);

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.summaries").isArray())
                    .andExpect(jsonPath("$.summaries.length()").value(2))
                    .andExpect(jsonPath("$.summaries[0].accountState").value("REGISTERED"))
                    .andExpect(jsonPath("$.summaries[0].role").value("USER"));
        }

        @Test
        @DisplayName("요청 ID 중 일부만 존재하는 경우 — 존재하는 사용자만 반환한다 (Mixed)")
        void happyPath_mixedExistence_returnsOnlyFound() throws Exception {
            UUID existingId = UUID.randomUUID();
            UUID missingId = UUID.randomUUID();
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of(existingId, missingId));
            BatchUserSummaryResponse response = new BatchUserSummaryResponse(List.of(
                    new UserSummary(existingId, "REGISTERED", "USER", "닉네임")
            ));
            when(batchSummaryService.findBatch(anyList())).thenReturn(response);

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.summaries.length()").value(1))
                    .andExpect(jsonPath("$.summaries[0].id").value(existingId.toString()));
        }

        @Test
        @DisplayName("GUEST 역할 사용자를 포함한 batch 조회 — role=null 로 반환된다")
        void happyPath_guestUser_roleIsNull() throws Exception {
            UUID guestId = UUID.randomUUID();
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of(guestId));
            BatchUserSummaryResponse response = new BatchUserSummaryResponse(List.of(
                    new UserSummary(guestId, "GUEST", null, null)
            ));
            when(batchSummaryService.findBatch(anyList())).thenReturn(response);

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.summaries[0].accountState").value("GUEST"))
                    .andExpect(jsonPath("$.summaries[0].role").isEmpty());
        }
    }

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("모든 ID가 존재하지 않는 경우 — 빈 summaries 반환 (404 아님)")
        void edgeCase_allMissing_returnsEmptySummaries() throws Exception {
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of(UUID.randomUUID()));
            when(batchSummaryService.findBatch(anyList()))
                    .thenReturn(new BatchUserSummaryResponse(List.of()));

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.summaries").isArray())
                    .andExpect(jsonPath("$.summaries.length()").value(0));
        }

        @Test
        @DisplayName("userIds 100개 — 최대 허용 크기 요청 성공")
        void edgeCase_maxSize100_returns200() throws Exception {
            List<UUID> ids = java.util.stream.Stream
                    .generate(UUID::randomUUID)
                    .limit(100)
                    .toList();
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(ids);
            when(batchSummaryService.findBatch(anyList()))
                    .thenReturn(new BatchUserSummaryResponse(List.of()));

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("X-Turtle-Internal-Service 헤더 없음 → 401")
        void negativeCase_noInternalHeader_returns401() throws Exception {
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of(UUID.randomUUID()));

            mockMvc.perform(post(ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("userIds가 빈 목록 → 400 (검증 실패)")
        void negativeCase_emptyUserIds_returns400() throws Exception {
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(List.of());

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("userIds가 101개 → 400 (크기 초과)")
        void negativeCase_over100UserIds_returns400() throws Exception {
            List<UUID> ids = java.util.stream.Stream
                    .generate(UUID::randomUUID)
                    .limit(101)
                    .toList();
            BatchUserSummaryRequest request = new BatchUserSummaryRequest(ids);

            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("userIds 필드 누락 → 400")
        void negativeCase_missingUserIds_returns400() throws Exception {
            mockMvc.perform(post(ENDPOINT)
                            .header(INTERNAL_HEADER, "engagement-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
