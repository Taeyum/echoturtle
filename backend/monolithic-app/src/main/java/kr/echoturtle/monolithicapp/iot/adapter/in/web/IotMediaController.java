package kr.echoturtle.monolithicapp.iot.adapter.in.web;

import kr.echoturtle.monolithicapp.iot.application.IotMediaStorageService;
import kr.echoturtle.monolithicapp.iot.application.IotMediaStorageService.StoredMedia;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * IoT 디바이스 전용 미디어 업로드 컨트롤러.
 *
 * <p>S3 presigned PUT 패턴을 폐기하고 디바이스가 multipart/form-data 로 백엔드에 직접 업로드하는
 * 패턴으로 전환됨 (2026-05). 백엔드는 호스트 디스크
 * ({@code iot.media.storage.path}) 에 저장하고 binary relay URL 을 응답한다.</p>
 *
 * <p>인증: {@link kr.echoturtle.monolithicapp.iot.config.IotApiKeyAuthFilter} 가
 * {@code X-IoT-API-Key} 헤더로 검증. JWT 와 무관.</p>
 *
 * <p>경로 prefix {@code /api/v1/iot/media} — Spring Security 체인이 {@code /api/v1/iot/media/**}
 * 패턴으로 분리되어 별도 보안 정책 적용 (POST 인증, GET permitAll).</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/media")
@RequiredArgsConstructor
public class IotMediaController {

    private final IotMediaStorageService storage;

    /**
     * 디바이스가 multipart/form-data 로 이미지 1건을 업로드한다.
     *
     * <pre>{@code
     * POST /api/v1/iot/media
     * X-IoT-API-Key: <env IOT_API_KEY>
     * Content-Type: multipart/form-data; boundary=...
     *
     * --...
     * Content-Disposition: form-data; name="file"; filename="capture.jpg"
     * Content-Type: image/jpeg
     *
     * <binary>
     * --...--
     * }</pre>
     *
     * <p>응답:</p>
     * <pre>{@code
     * { "imageUrl": "/api/v1/iot/media/binary?key=2026/05/22/{uuid}.jpg" }
     * }</pre>
     *
     * @param file multipart 필드 {@code file} — JPEG / PNG / WebP 만 허용
     * @return 저장된 미디어의 binary relay public URL
     * @since 2026-05
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(
            @RequestParam("file") final MultipartFile file
    ) {
        final StoredMedia stored = this.storage.store(file);

        log.info("iot.media.upload accepted key={} size={}B", stored.key(), file.getSize());

        return ResponseEntity.ok(new UploadResponse(stored.publicUrl()));
    }

    /**
     * 업로드 응답 본문.
     *
     * @param imageUrl 디바이스가 MQTT envelope 의 {@code data.image_url} 에 채울 binary relay URL
     */
    public record UploadResponse(String imageUrl) {
    }
}
