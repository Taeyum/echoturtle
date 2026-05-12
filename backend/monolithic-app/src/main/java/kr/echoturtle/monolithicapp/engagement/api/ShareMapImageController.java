package kr.echoturtle.monolithicapp.engagement.api;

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

    public ShareMapImageController(final RestClient restClient) {
        this.restClient = restClient;
    }

    @GetMapping("/map-image")
    public ResponseEntity<byte[]> proxyKakaoMapImage(@RequestParam("source") final String source) {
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
                .header(HttpHeaders.CONTENT_TYPE, contentType == null ? MediaType.IMAGE_PNG_VALUE : contentType.toString())
                .body(upstream.getBody());
    }
}
