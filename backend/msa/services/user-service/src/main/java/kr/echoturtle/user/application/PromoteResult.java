package kr.echoturtle.user.application;

import kr.echoturtle.user.domain.User;

/**
 * {@link UserCommandService#promoteOrCreate} 반환값을 담는 레코드.
 *
 * <p>promote 또는 신규 생성 후 {@link User}와 함께 신규 생성 여부를 전달한다.
 * auth-service가 JWT 발급 시 신규 가입 분기 처리에 이 값을 사용한다.</p>
 *
 * @param user            승격 또는 신규 생성된 {@link User}
 * @param wasNewlyCreated {@code true}이면 이번 호출로 신규 사용자가 생성된 것이고,
 *                        {@code false}이면 기존 사용자가 승격되거나 기존 OAuth 연결을 재사용한 것이다
 * @since 2026-05-16
 */
public record PromoteResult(User user, boolean wasNewlyCreated) {}
