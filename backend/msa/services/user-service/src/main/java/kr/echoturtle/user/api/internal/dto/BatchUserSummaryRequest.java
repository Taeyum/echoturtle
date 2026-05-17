package kr.echoturtle.user.api.internal.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * 사용자 요약 일괄 조회 요청 DTO.
 *
 * <p>최대 100개의 UUID를 한 번에 조회하여 N+1 호출을 방지한다.
 * 요청 ID 중 존재하지 않는 ID는 결과에서 제외되며 404를 반환하지 않는다.</p>
 *
 * @param userIds 조회할 사용자 ID 목록 (1..100)
 * @since 2026-05-17
 */
public record BatchUserSummaryRequest(
        @NotEmpty(message = "userIds는 비어있을 수 없습니다")
        @Size(max = 100, message = "userIds는 최대 100개까지 허용됩니다")
        List<UUID> userIds
) {}
