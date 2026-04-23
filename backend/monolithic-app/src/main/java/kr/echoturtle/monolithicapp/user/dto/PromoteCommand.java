package kr.echoturtle.monolithicapp.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 게스트 사용자를 등록 회원으로 전환하는 커맨드 DTO.
 *
 * <p>OAuth 로그인 성공 후 {@link kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase}에서
 * 게스트 세션 보유 시 {@link kr.echoturtle.monolithicapp.user.application.UserService#promoteToRegistered}에
 * 전달한다.</p>
 *
 * <p>필드명은 auth 도메인 호출부({@code OAuthLoginUseCase})와의 하위 호환을 위해
 * {@code externalId}/{@code provider}로 유지한다.</p>
 *
 * @param email       이메일 주소 (OAuth provider 동의에 따라 없을 수 있음 — nullable)
 * @param externalId  OAuth provider 측 사용자 ID
 * @param provider    OAuth provider 식별자 (KAKAO/GOOGLE/NAVER)
 * @param displayName 표시 이름 (nullable)
 * @since 2026-04-23
 */
public record PromoteCommand(
        @Email String email,
        @NotBlank String externalId,
        @NotBlank String provider,
        String displayName
) {}
