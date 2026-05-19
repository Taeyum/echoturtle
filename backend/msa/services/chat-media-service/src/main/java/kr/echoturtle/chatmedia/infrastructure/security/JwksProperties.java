package kr.echoturtle.chatmedia.infrastructure.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code chat-media.security.jwt.*} 프로퍼티를 바인딩하는 JWKS 설정 record.
 *
 * <p>chat-media-service 가 auth-service 의 JWKS 엔드포인트로부터 공개키를 fetch 하여
 * STOMP CONNECT 프레임의 JWT 를 자체 검증할 때 사용한다.</p>
 *
 * @param issuer       JWT iss 클레임 기대값 (환경변수 {@code JWT_ISSUER} 주입)
 * @param audience     JWT aud 클레임 기대값 (환경변수 {@code JWT_AUDIENCE} 주입, 기본 {@code turtle-api})
 * @param jwksUri      auth-service JWKS 엔드포인트 URL
 * @param cacheTtlSeconds JWKS 캐시 TTL (초). 만료 후 다음 검증 시 fetch 재시도
 * @since 2026-05-19
 */
@Validated
@ConfigurationProperties(prefix = "chat-media.security.jwt")
public record JwksProperties(
        @NotBlank String issuer,
        @NotBlank String audience,
        @NotBlank String jwksUri,
        @Positive long cacheTtlSeconds
) {}
