package kr.echoturtle.engagement.infrastructure.client;

import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * RestClient 기반 {@link RobotCollectionLiveTrashPort} 구현체.
 *
 * <p>robot-collection-service 의 {@code GET /internal/raids/{raidId}/trash-stats} 와
 * {@code GET /internal/raids/{raidId}/trash-photos} 를 동기 호출하여 실시간 통계를 조회한다.</p>
 *
 * <p>robot-collection-service 가 404 를 반환하면 {@link RaidNotFoundUpstream} 을 반환한다.
 * connect/read timeout 은 각 3 초를 적용한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Component
public class RobotCollectionLiveTrashRestClient implements RobotCollectionLiveTrashPort {

    private final RestClient restClient;

    /**
     * robot-collection-service base URL 과 {@link RestClient.Builder} 를 주입받아 초기화한다.
     *
     * @param builder            Spring 자동 구성 {@link RestClient.Builder} 빈
     * @param robotCollectionUrl robot-collection-service 기본 URL
     */
    public RobotCollectionLiveTrashRestClient(
            final RestClient.Builder builder,
            @Value("${engagement.robot-collection-service.url:http://robot-collection-service:8080}")
            final String robotCollectionUrl) {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        this.restClient = builder
                .baseUrl(robotCollectionUrl)
                .requestFactory(factory)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LiveStatsResult fetchLiveStats(final UUID raidId) {
        log.debug("robot-collection live trash stats 조회 raidId={}", raidId);
        try {
            final LiveStatsUpstreamDto body = this.restClient.get()
                    .uri("/internal/raids/{raidId}/trash-stats", raidId)
                    .retrieve()
                    .body(LiveStatsUpstreamDto.class);
            if (body == null) {
                log.warn("robot-collection live stats 응답 본문이 null raidId={}", raidId);
                return new RaidNotFoundUpstream();
            }
            final List<TrashTypeCountView> items = body.collectionByType().stream()
                    .map(d -> new TrashTypeCountView(d.classId(), d.className(), d.count()))
                    .toList();
            return new LiveStatsResult.Ok(body.raidId(), body.totalCount(), items, body.updatedAt());
        } catch (final HttpClientErrorException.NotFound ex) {
            log.debug("robot-collection live stats 404 — 레이드 미존재 raidId={}", raidId);
            return new RaidNotFoundUpstream();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LivePhotosResult fetchLivePhotos(final UUID raidId, final int classId, final int size) {
        log.debug("robot-collection live trash photos 조회 raidId={} classId={} size={}", raidId, classId, size);
        try {
            final LivePhotosUpstreamDto body = this.restClient.get()
                    .uri("/internal/raids/{raidId}/trash-photos?classId={classId}&size={size}",
                            raidId, classId, size)
                    .retrieve()
                    .body(LivePhotosUpstreamDto.class);
            if (body == null) {
                log.warn("robot-collection live photos 응답 본문이 null raidId={}", raidId);
                return new RaidNotFoundUpstream();
            }
            final List<PhotoItemView> photos = body.photos().stream()
                    .map(d -> new PhotoItemView(
                            d.detectionId(), d.classId(), d.className(), d.imageUrl(), d.observedAt()))
                    .toList();
            return new LivePhotosResult.Ok(body.raidId(), body.classId(), photos);
        } catch (final HttpClientErrorException.NotFound ex) {
            log.debug("robot-collection live photos 404 — 레이드 미존재 raidId={}", raidId);
            return new RaidNotFoundUpstream();
        }
    }

    // ─── 내부 역직렬화 record ─────────────────────────────────────────────────

    private record LiveStatsUpstreamDto(
            UUID raidId,
            long totalCount,
            List<TrashTypeCountDto> collectionByType,
            OffsetDateTime updatedAt
    ) {}

    private record TrashTypeCountDto(int classId, String className, long count) {}

    private record LivePhotosUpstreamDto(
            UUID raidId,
            int classId,
            List<PhotoItemDto> photos
    ) {}

    private record PhotoItemDto(
            UUID detectionId,
            int classId,
            String className,
            String imageUrl,
            OffsetDateTime observedAt
    ) {}
}
