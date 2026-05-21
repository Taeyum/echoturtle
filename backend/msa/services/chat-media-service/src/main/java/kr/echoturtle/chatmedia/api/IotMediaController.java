package kr.echoturtle.chatmedia.api;

import jakarta.validation.Valid;
import kr.echoturtle.chatmedia.api.dto.IotPresignedUrlRequest;
import kr.echoturtle.chatmedia.api.dto.IotPresignedUrlResponse;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlCommand;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * IoT 디바이스 전용 미디어 업로드 컨트롤러.
 *
 * <p>인증: {@link kr.echoturtle.chatmedia.config.IotApiKeyAuthFilter} 가
 * {@code X-IoT-API-Key} 헤더로 검증한다. JWT 와 무관.</p>
 *
 * <p>경로 prefix {@code /api/v1/iot/media} — {@link kr.echoturtle.chatmedia.config.IotApiKeySecurityConfig}
 * 가 {@code /api/v1/iot/media/**} 패턴으로 별도 보안 정책을 적용한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/iot/media")
@RequiredArgsConstructor
public class IotMediaController {

    private final IssueIotMediaUploadUrlUseCase issueIotMediaUploadUrl;

    /**
     * 사진 업로드용 presigned PUT URL 을 발급한다.
     *
     * @param request 발급 요청 본문 (robot_id, content_type)
     * @return uploadUrl + imageUrl + objectKey + TTL
     * @since 2026-05
     */
    @PostMapping("/presigned")
    public ResponseEntity<IotPresignedUrlResponse> issuePresignedUrl(
            @Valid @RequestBody final IotPresignedUrlRequest request
    ) {
        final IssueIotMediaUploadUrlResult result = this.issueIotMediaUploadUrl.issue(
                new IssueIotMediaUploadUrlCommand(request.robotId(), request.contentType()));

        log.info("iot.media.presign.issued robotId={} objectKey={}", request.robotId(), result.objectKey());

        return ResponseEntity.ok(new IotPresignedUrlResponse(
                result.uploadUrl(),
                result.imageUrl(),
                result.objectKey(),
                result.expiresIn()));
    }
}
