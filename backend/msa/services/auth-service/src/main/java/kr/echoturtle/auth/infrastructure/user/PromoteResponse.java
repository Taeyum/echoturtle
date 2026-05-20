package kr.echoturtle.auth.infrastructure.user;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * user-service {@code POST /internal/users/promote} 응답 body.
 *
 * <p>{@code wasNewlyCreated} 는 contract drift 감지 목적으로 wrapper {@code Boolean} 으로 선언한다.
 * user-service 의 구버전 응답 / rolling deploy 중 JSON field 누락 시 Jackson 이 primitive false 로
 * silent default 하는 것을 차단한다. null 감지 시 {@link WebClientUserServiceClient} 가
 * {@code UserServiceUnavailableException} 으로 fail-closed 처리한다.</p>
 *
 * <p>nickname / email / profileImageUrl / 시각 필드는 monolithic {@code AuthSessionResponse.user}
 * parity 회복을 위해 user-service 응답에서 함께 전달된다 (2026-05-20 추가).</p>
 *
 * @param userId           생성/승격된 사용자 ID
 * @param role             사용자 역할 (GUEST 상태이면 null)
 * @param accountState     계정 상태
 * @param email            이메일 (nullable)
 * @param nickname         닉네임 (nullable)
 * @param profileImageUrl  프로필 이미지 URL (nullable)
 * @param guestId          게스트 세션 ID (REGISTERED 이면 null)
 * @param promotedAt       REGISTERED 전환 시각 (nullable)
 * @param anonymizedAt     익명화 시각 (nullable)
 * @param lastActiveAt     마지막 활동 시각
 * @param createdAt        계정 생성 시각
 * @param wasNewlyCreated  {@code true}이면 이번 호출로 신규 사용자가 생성된 것이고,
 *                         {@code false}이면 기존 사용자가 승격되거나 기존 OAuth 연결을 재사용한 것이다.
 *                         {@code null}은 contract drift 로 간주하여 호출 측에서 거절한다.
 * @since 2026-05-10
 */
public record PromoteResponse(
        UUID userId,
        String role,
        String accountState,
        String email,
        String nickname,
        String profileImageUrl,
        UUID guestId,
        Instant promotedAt,
        Instant anonymizedAt,
        Instant lastActiveAt,
        OffsetDateTime createdAt,
        Boolean wasNewlyCreated
) {}
