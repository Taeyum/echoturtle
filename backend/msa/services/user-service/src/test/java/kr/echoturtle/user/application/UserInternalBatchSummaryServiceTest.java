package kr.echoturtle.user.application;

import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/**
 * {@link UserInternalBatchSummaryService} 단위 테스트.
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserInternalBatchSummaryService 단위 테스트")
class UserInternalBatchSummaryServiceTest {

    @Mock
    UserRepository userRepository;

    @InjectMocks
    UserInternalBatchSummaryService service;

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("유효한 ID 목록 → 해당 사용자 요약 반환")
        void findBatch_validIds_returnsSummaries() {
            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();
            User user1 = User.newRegistered(id1, "user1@test.com", "닉네임1");
            User user2 = User.newRegistered(id2, "user2@test.com", "닉네임2");
            when(userRepository.findAllById(List.of(id1, id2))).thenReturn(List.of(user1, user2));

            BatchUserSummaryResponse result = service.findBatch(List.of(id1, id2));

            assertThat(result.summaries()).hasSize(2);
            assertThat(result.summaries()).extracting("accountState")
                    .containsOnly("REGISTERED");
            assertThat(result.summaries()).extracting("role")
                    .containsOnly("USER");
        }

        @Test
        @DisplayName("GUEST 사용자 포함 → role=null 로 반환")
        void findBatch_guestUser_roleIsNull() {
            UUID guestId = UUID.randomUUID();
            User guestUser = User.newGuest(guestId, UUID.randomUUID());
            when(userRepository.findAllById(List.of(guestId))).thenReturn(List.of(guestUser));

            BatchUserSummaryResponse result = service.findBatch(List.of(guestId));

            assertThat(result.summaries()).hasSize(1);
            assertThat(result.summaries().get(0).role()).isNull();
            assertThat(result.summaries().get(0).accountState()).isEqualTo("GUEST");
        }
    }

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("일부 ID가 존재하지 않는 경우 — 존재하는 사용자만 반환")
        void findBatch_partiallyMissing_returnsOnlyFound() {
            UUID existingId = UUID.randomUUID();
            UUID missingId = UUID.randomUUID();
            User user = User.newRegistered(existingId, "user@test.com", "닉네임");
            when(userRepository.findAllById(anyList())).thenReturn(List.of(user));

            BatchUserSummaryResponse result = service.findBatch(List.of(existingId, missingId));

            assertThat(result.summaries()).hasSize(1);
            assertThat(result.summaries().get(0).id()).isEqualTo(existingId);
        }

        @Test
        @DisplayName("빈 목록 → 빈 결과 반환 (DB 조회 없음)")
        void findBatch_emptyList_returnsEmpty() {
            BatchUserSummaryResponse result = service.findBatch(List.of());

            assertThat(result.summaries()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("null 전달 → NullPointerException")
        void findBatch_null_throwsNPE() {
            assertThatThrownBy(() -> service.findBatch(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("모든 ID가 없는 경우 — 빈 summaries 반환 (예외 없음)")
        void findBatch_allMissing_returnsEmpty() {
            when(userRepository.findAllById(anyList())).thenReturn(List.of());

            BatchUserSummaryResponse result = service.findBatch(List.of(UUID.randomUUID()));

            assertThat(result.summaries()).isEmpty();
        }
    }
}
