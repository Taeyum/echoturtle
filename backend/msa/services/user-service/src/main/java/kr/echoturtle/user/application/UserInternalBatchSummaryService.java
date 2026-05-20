package kr.echoturtle.user.application;

import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse.UserSummary;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 사용자 요약 일괄 조회 유스케이스를 처리한다.
 *
 * <p>engagement-service 의 N+1 회피용 batch lookup server-side 구현체이다.
 * 요청 ID 중 존재하지 않는 ID는 결과에서 조용히 제외한다 (부분 실패 허용 정책).</p>
 *
 * @since 2026-05-17
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserInternalBatchSummaryService {

    private final UserRepository userRepository;

    /**
     * 사용자 ID 목록으로 요약 정보를 일괄 조회한다.
     *
     * <p>존재하지 않는 ID는 결과에서 제외된다.
     * 모든 ID가 존재하지 않으면 빈 목록을 반환한다.</p>
     *
     * @param userIds 조회할 사용자 ID 목록 (null 불가)
     * @return 사용자 요약 일괄 응답 DTO
     */
    public BatchUserSummaryResponse findBatch(List<UUID> userIds) {
        Objects.requireNonNull(userIds, "userIds must not be null");
        if (userIds.isEmpty()) {
            return new BatchUserSummaryResponse(List.of());
        }
        List<User> users = this.userRepository.findAllById(userIds);
        List<UserSummary> summaries = users.stream()
                .map(this::toSummary)
                .toList();
        return new BatchUserSummaryResponse(summaries);
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(
                user.getId(),
                user.getAccountState().name(),
                user.getRole() != null ? user.getRole().name() : null,
                user.getNickname()
        );
    }
}
