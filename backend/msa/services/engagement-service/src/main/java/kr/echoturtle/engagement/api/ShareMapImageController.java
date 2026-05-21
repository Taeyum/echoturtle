package kr.echoturtle.engagement.api;

import org.springframework.beans.factory.annotation.Qualifier;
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
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

/**
 * Kakao 지도 static 이미지 proxy 컨트롤러 — 인증 불필요(공개 엔드포인트).
 *
 * <p>SecurityConfig 에서 {@code /api/v1/share/map-image} 는 {@code permitAll} 로 선언되어 있다.</p>
 *
 * <p>SSRF 방지를 위해 {@code *.daum.net} 도메인만 허용한다.
 * 허용되지 않은 host 요청은 400 을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/share")
public class ShareMapImageController {

    private static final Set<String> ALLOWED_HOSTS = Set.of(
            "map0.daum.net",
            "map1.daum.net",
            "map2.daum.net",
            "map3.daum.net",
            "map4.daum.net",
            "map.daum.net"
    );

    private final RestClient restClient;

    /**
     * Kakao 지도 이미지 프록시 전용 RestClient 를 주입받아 초기화한다.
     *
     * @param restClient {@code kakaoMapRestClient} qualifier RestClient
     * @since 2026-05-18
     */
    public ShareMapImageController(
            @Qualifier("kakaoMapRestClient") final RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * Kakao 지도 static 이미지를 프록시하여 반환한다.
     *
     * <p>허용되지 않은 호스트 또는 스킴이면 400 을 반환한다.
     * 이미지 응답은 6시간 public 캐시를 적용한다.</p>
     *
     * @param source Kakao 지도 이미지 URL (daum.net 허용 host 한정)
     * @return 이미지 바이트 응답
     * @since 2026-05-18
     */
    @GetMapping("/map-image")
    public ResponseEntity<byte[]> proxyKakaoMapImage(
            @RequestParam("source") final String source) {
        final URI uri = URI.create(source);
        final String scheme = uri.getScheme();
        final String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);

        if (!("http".equals(scheme) || "https".equals(scheme)) || !ALLOWED_HOSTS.contains(host)) {
            return ResponseEntity.badRequest().build();
        }

        final ResponseEntity<byte[]> upstream = this.restClient
                .get()
                .uri(uri)
                .retrieve()
                .toEntity(byte[].class);

        final MediaType contentType = upstream.getHeaders().getContentType();
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(6)).cachePublic())
                .header(HttpHeaders.CONTENT_TYPE,
                        contentType == null ? MediaType.IMAGE_PNG_VALUE : contentType.toString())
                .body(upstream.getBody());
    }
}
