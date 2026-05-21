package kr.echoturtle.chatmedia.api;

import kr.echoturtle.chatmedia.application.port.FetchIotMediaBinaryUseCase;
import kr.echoturtle.chatmedia.application.port.FetchIotMediaBinaryUseCase.IotMediaBinary;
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
 * <p>S3 를 비공개로 유지한 채 백엔드가 자기 IAM 키로 객체를 받아 클라이언트에 stream relay 한다.
 * 채팅 사진 binary relay 와 동일 패턴이며, 권한 검증 없음 — IoT trash_detection 이미지는 공개 데이터.</p>
 *
 * <p>{@link kr.echoturtle.chatmedia.config.IotApiKeySecurityConfig} 의 securityMatcher 안에서
 * GET 은 permitAll 로 설정되어 {@code X-IoT-API-Key} 헤더 없이 호출 가능하다.</p>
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

    /**
     * S3 객체 binary 스트림을 relay 한다.
     *
     * <p>Cache-Control 은 1 일 public, ETag 는 S3 발급값 그대로 사용한다.</p>
     *
     * @param objectKey S3 객체 키 ({@code iot/} prefix 필수)
     * @return binary stream + Cache-Control + ETag
     * @since 2026-05
     */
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
