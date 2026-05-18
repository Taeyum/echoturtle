package kr.echoturtle.monolithicapp.iot.adapter.in.web;

import kr.echoturtle.monolithicapp.iot.application.port.in.FetchIotMediaBinaryUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.FetchIotMediaBinaryUseCase.IotMediaBinary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/**
 * IoT 미디어 binary relay 컨트롤러.
 *
 * <p>S3 를 비공개로 유지한 채 백엔드가 자기 IAM 키로 객체를 받아 클라이언트에 stream relay.
 * 채팅 사진({@code ChatPhotoBinaryController}) 과 동일 패턴이며, 권한 검증은 없음 — IoT
 * trash_detection 이미지는 공개 데이터로 취급.</p>
 *
 * <p>경로: {@code GET /api/v1/iot/media/binary?key={objectKey}}. {@code IotApiKeySecurityConfig}
 * 의 securityMatcher 안에서 GET 은 permitAll 로 설정되어 X-IoT-API-Key 헤더 없이 호출 가능.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/media")
@RequiredArgsConstructor
public class IotMediaBinaryController {

    private static final long CACHE_MAX_AGE_SECONDS = 86_400L;

    private final FetchIotMediaBinaryUseCase fetchIotMediaBinary;

    @GetMapping("/binary")
    public ResponseEntity<StreamingResponseBody> fetchBinary(@RequestParam("key") final String objectKey) {
        final IotMediaBinary binary = this.fetchIotMediaBinary.fetch(objectKey);

        final HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(
                CacheControl.maxAge(CACHE_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePublic().getHeaderValue()
        );
        if (binary.etag() != null && !binary.etag().isBlank()) {
            headers.setETag(binary.etag());
        }

        log.debug("iot.media.binary relay objectKey={}", objectKey);

        final StreamingResponseBody responseBody = outputStream -> {
            try (InputStream inputStream = binary.stream()) {
                inputStream.transferTo(outputStream);
                outputStream.flush();
            }
        };

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .body(responseBody);
    }
}
