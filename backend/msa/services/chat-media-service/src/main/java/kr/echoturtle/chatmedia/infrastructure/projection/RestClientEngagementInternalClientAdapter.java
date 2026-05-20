package kr.echoturtle.chatmedia.infrastructure.projection;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;
import java.util.UUID;

/**
 * RestClient 기반 engagement-service 내부 API 구현체.
 *
 * <p>{@code GET /internal/raids/{raidId}/photo-permission?userId={uid}} 를 호출하여
 * 사진 권한 결정에 필요한 host/participant snapshot 을 조회한다.
 * HTTP 통신 실패(4xx/5xx/timeout) 시 {@link Optional#empty()} 를 반환한다 —
 * 호출자가 fallback failure 로 처리하여 503 을 던지도록 한다.</p>
 *
 * <p>{@code chat-media.engagement-service.enabled=true} (기본값) 인 경우에만 활성화되어
 * {@link NoopEngagementInternalClientAdapter} 보다 우선한다.</p>
 *
 * @since 2026-05-21
 */
@Slf4j
@Primary
@Component
@ConditionalOnProperty(name = "chat-media.engagement-service.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class RestClientEngagementInternalClientAdapter implements EngagementInternalClientAdapter {

    @Qualifier("engagementServiceRestClient")
    private final RestClient restClient;

    @Override
    public Optional<EngagementPermissionSnapshot> findRaidPermission(
            final UUID raidId, final UUID requesterId) {
        try {
            final PhotoPermissionDto dto = this.restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/raids/{raidId}/photo-permission")
                            .queryParam("userId", requesterId)
                            .build(raidId))
                    .retrieve()
                    .body(PhotoPermissionDto.class);

            if (dto == null) {
                log.warn("engagement photo-permission 응답 null — raidId={}, userId={}",
                        raidId, requesterId);
                return Optional.empty();
            }
            return Optional.of(new EngagementPermissionSnapshot(dto.hostUserId(), dto.participant()));
        } catch (final RestClientException e) {
            log.warn("engagement photo-permission 호출 실패 — raidId={}, userId={}, reason={}",
                    raidId, requesterId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * engagement-service {@code /internal/raids/{raidId}/photo-permission} 응답 DTO.
     *
     * @param hostUserId  레이드 주최자 ID
     * @param participant 활성 참여자 여부
     * @since 2026-05-21
     */
    record PhotoPermissionDto(UUID hostUserId, boolean participant) {}
}
