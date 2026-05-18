package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Kakao 지도 이미지 proxy 엔드포인트를 제공한다.
 *
 * <p>허용된 host 목록({@code engagement.share.map-image.allowed-hosts}) 에 포함된 URL 만
 * proxy 하여 SSRF(Server-Side Request Forgery) 를 방지한다.
 * 비허용 host 요청은 400 ENG_020(INVALID_PROXY_HOST) 으로 거부한다.</p>
 *
 * <p>응답에 {@code Cache-Control: public, max-age=21600} (6시간) 헤더를 설정하여
 * 반복 proxy 요청을 최소화한다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/share")
@RequiredArgsConstructor
public class ShareMapImageController {

    /** 6시간(초) — 지도 이미지 캐시 유효 기간. */
    private static final long CACHE_MAX_AGE_SECONDS = 6 * 60 * 60;

    private final RestClient restClient;

    @Value("${engagement.share.map-image.allowed-hosts}")
    private List<String> allowedHosts;

    /**
     * 허용된 host 의 지도 이미지 URL 을 proxy 하여 반환한다.
     *
     * <p>허용되지 않은 host 의 URL 은 400 ENG_020 으로 거부한다.
     * 응답 Content-Type 은 upstream 응답을 그대로 유지하며,
     * Cache-Control: public, max-age=21600 헤더를 추가한다.</p>
     *
     * @param url proxy 대상 이미지 URL
     * @return proxy 이미지 응답 (Content-Type upstream 유지, Cache-Control 6h)
     * @throws BusinessException 허용되지 않은 host 요청 시 (ENG_020)
     * @since 2026-05-17
     */
    @GetMapping("/map-image")
    public ResponseEntity<byte[]> proxyMapImage(@RequestParam final String url) {
        validateHost(url);

        final byte[] imageBytes = this.restClient.get()
                .uri(URI.create(url))
                .retrieve()
                .body(byte[].class);

        final CacheControl cacheControl = CacheControl
                .maxAge(CACHE_MAX_AGE_SECONDS, TimeUnit.SECONDS)
                .cachePublic();

        return ResponseEntity.ok()
                .cacheControl(cacheControl)
                .contentType(resolveContentType(url))
                .body(imageBytes != null ? imageBytes : new byte[0]);
    }

    /**
     * URL host 가 허용 목록에 포함되어 있는지 검증한다.
     *
     * @param url 검증 대상 URL
     * @throws BusinessException host 가 허용 목록에 없으면 ENG_020
     * @since 2026-05-17
     */
    private void validateHost(final String url) {
        final String host;
        try {
            host = URI.create(url).getHost();
        } catch (final IllegalArgumentException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_PROXY_HOST);
        }
        if (host == null || !this.allowedHosts.contains(host)) {
            throw new BusinessException(EngagementErrorCode.INVALID_PROXY_HOST);
        }
    }

    /**
     * URL 확장자 기반으로 Content-Type 을 결정한다.
     *
     * <p>결정 불가 시 {@code image/png} 를 기본값으로 반환한다.</p>
     *
     * @param url 이미지 URL
     * @return MediaType
     * @since 2026-05-17
     */
    private static MediaType resolveContentType(final String url) {
        final String lower = url.toLowerCase();
        if (lower.contains(".jpg") || lower.contains(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lower.contains(".gif")) {
            return MediaType.IMAGE_GIF;
        }
        return MediaType.IMAGE_PNG;
    }
}
