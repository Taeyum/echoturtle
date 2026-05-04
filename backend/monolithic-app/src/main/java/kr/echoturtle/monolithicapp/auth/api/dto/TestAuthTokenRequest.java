package kr.echoturtle.monolithicapp.auth.api.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * 테스트용 Access JWT subject 요청.
 *
 * @param userId       JWT subject로 사용할 사용자 ID
 * @param role         사용자 role. 비어 있으면 USER로 처리한다.
 * @param accountState 계정 상태. 비어 있으면 REGISTERED로 처리한다.
 * @param guestId      게스트 연결 ID. 필요하지 않으면 null
 * @since 2026-05-04
 */
public record TestAuthTokenRequest(
        @NotNull UUID userId,
        String role,
        String accountState,
        UUID guestId
) {}
