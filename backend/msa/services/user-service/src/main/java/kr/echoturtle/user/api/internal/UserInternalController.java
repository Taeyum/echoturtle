package kr.echoturtle.user.api.internal;

import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryRequest;
import kr.echoturtle.user.api.internal.dto.BatchUserSummaryResponse;
import kr.echoturtle.user.application.UserInternalBatchSummaryService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.application.UserSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * service-to-service 전용 내부 사용자 조회 API를 제공한다.
 *
 * <p>Gateway의 외부 라우팅에서 {@code /internal/**}는 미등록이므로 외부 클라이언트가 접근할 수 없다.
 * user-service {@code SecurityConfig}의 {@code /internal/**} 규칙에 따라
 * {@code X-Turtle-Internal-Service} 헤더 기반 {@code ROLE_INTERNAL_SERVICE} 인증이 필요하다.</p>
 *
 * @since 2026-05-16
 */
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class UserInternalController {

    private final UserQueryService userQueryService;
    private final UserInternalBatchSummaryService batchSummaryService;

    /**
     * auth-service 내부 호출용 사용자 스냅샷을 반환한다.
     *
     * <p>JWT 갱신 시 role/accountState의 신뢰 출처(SoT)를 제공한다.
     * 익명화된 계정이면 404를 반환하여 fail-closed 정책을 적용한다.</p>
     *
     * @param userId 사용자 ID (path variable)
     * @return 사용자 스냅샷 응답 DTO (HTTP 200)
     */
    @GetMapping("/{userId}/snapshot")
    public ResponseEntity<UserSnapshotResponse> getSnapshot(@PathVariable UUID userId) {
        UserSnapshot snapshot = this.userQueryService.getSnapshot(userId);
        return ResponseEntity.ok(UserSnapshotResponse.from(snapshot));
    }

    /**
     * 사용자 요약 정보를 일괄 조회한다.
     *
     * <p>engagement-service 의 N+1 회피용 batch lookup endpoint이다.
     * 요청 ID 중 존재하지 않는 ID는 결과에서 조용히 제외된다 (404 반환 없음).</p>
     *
     * @param request 조회할 사용자 ID 목록 (최대 100개)
     * @return 사용자 요약 일괄 응답 (HTTP 200)
     */
    @PostMapping("/summary/batch")
    public ResponseEntity<BatchUserSummaryResponse> getBatchSummary(
            @Valid @RequestBody BatchUserSummaryRequest request) {
        BatchUserSummaryResponse response = this.batchSummaryService.findBatch(request.userIds());
        return ResponseEntity.ok(response);
    }

    /**
     * 사용자 스냅샷 응답 DTO.
     *
     * <p>auth-service {@code UserServiceClient#getSnapshot} contract와 호환된다.</p>
     *
     * @param userId       사용자 ID
     * @param role         사용자 역할 (GUEST 상태이면 null)
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param anonymizedAt 익명화 시각 (활성 사용자이면 null)
     */
    public record UserSnapshotResponse(
            UUID userId,
            String role,
            String accountState,
            OffsetDateTime anonymizedAt
    ) {

        /**
         * {@link UserSnapshot}으로부터 응답 DTO를 생성한다.
         *
         * @param snapshot 서비스 계층의 스냅샷 DTO
         * @return 응답 DTO
         */
        public static UserSnapshotResponse from(UserSnapshot snapshot) {
            return new UserSnapshotResponse(
                snapshot.userId(),
                snapshot.role(),
                snapshot.accountState(),
                snapshot.anonymizedAt()
            );
        }
    }
}
