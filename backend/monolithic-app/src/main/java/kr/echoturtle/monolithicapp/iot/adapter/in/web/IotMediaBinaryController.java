package kr.echoturtle.monolithicapp.iot.adapter.in.web;

import kr.echoturtle.monolithicapp.iot.application.IotMediaStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * IoT 미디어 binary relay 컨트롤러.
 *
 * <p>S3 비공개 객체에서 GetObject relay 하던 패턴을 폐기하고, 호스트 디스크
 * ({@code iot.media.storage.path}) 의 정적 파일을 직접 읽어 응답하는 패턴으로 전환됨 (2026-05).
 * trash_detection 이미지는 공개 데이터로 취급하므로 권한 검증은 없음.</p>
 *
 * <p>경로: {@code GET /api/v1/iot/media/binary?key={key}}. {@code IotApiKeySecurityConfig}
 * 의 securityMatcher 안에서 GET 은 permitAll 로 설정되어 X-IoT-API-Key 헤더 없이 호출 가능.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/media")
@RequiredArgsConstructor
public class IotMediaBinaryController {

    /** 이미지 키는 UUID + 날짜 prefix 라 immutable 취급, 1년 캐시 가능. */
    private static final Duration CACHE_MAX_AGE = Duration.ofDays(365);

    private final IotMediaStorageService storage;

    /**
     * 디스크에 저장된 IoT 미디어를 다운로드한다.
     *
     * @param key 저장 시 응답으로 받은 base 디렉토리 기준 상대 경로 키
     * @return 파일 바이너리 + {@code Content-Type} (확장자 기반 추론) + {@code Cache-Control: max-age=1y, immutable}
     */
    @GetMapping("/binary")
    public ResponseEntity<Resource> relay(@RequestParam("key") final String key) {
        final Resource resource = this.storage.load(key);
        final MediaType mediaType = MediaTypeFactory.getMediaType(resource)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        log.debug("iot.media.binary relay key={} contentType={}", key, mediaType);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(CACHE_MAX_AGE).immutable())
                .body(resource);
    }
}
