package kr.echoturtle.monolithicapp.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 신규 등록 회원을 생성하는 커맨드 DTO.
 *
 * <p>OAuth 로그인 성공 후 {@link kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase}에서
 * 게스트 세션 없이 신규 가입할 때 {@link kr.echoturtle.monolithicapp.user.application.UserService#createRegistered}에
 * 전달한다.</p>
 *
 * <p>기존 (externalId+provider) 조합으로 OAuth 연결이 이미 존재하는 경우에는
 * {@link kr.echoturtle.monolithicapp.user.application.UserServiceImpl#createRegistered}가
 * 신규 사용자를 만들지 않고 기존 사용자를 반환하여 중복 생성을 방지한다.</p>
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
public record RegisterCommand(
        @Email String email,
        @NotBlank String externalId,
        @NotBlank String provider,
        String displayName
) {}
