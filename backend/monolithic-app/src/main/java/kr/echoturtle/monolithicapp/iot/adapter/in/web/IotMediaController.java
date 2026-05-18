package kr.echoturtle.monolithicapp.iot.adapter.in.web;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.iot.adapter.in.web.dto.IotPresignedUrlRequest;
import kr.echoturtle.monolithicapp.iot.adapter.in.web.dto.IotPresignedUrlResponse;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlCommand;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlResult;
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
 * <p>인증: {@link kr.echoturtle.monolithicapp.iot.config.IotApiKeyAuthFilter} 가
 * {@code X-IoT-API-Key} 헤더로 검증. JWT 와 무관.</p>
 *
 * <p>경로 prefix {@code /api/v1/iot/media} — Spring Security 체인이 {@code /api/v1/iot/media/**}
 * 패턴으로 분리되어 별도 보안 정책 적용. 글로벌 JWT 체인에서 격리됨.</p>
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
     * <pre>{@code
     * POST /api/v1/iot/media/presigned
     * X-IoT-API-Key: <env IOT_API_KEY>
     * Content-Type: application/json
     *
     * {"robot_id": "turtle_small_001", "content_type": "image/jpeg"}
     * }</pre>
     *
     * @param request 발급 요청 본문
     * @return uploadUrl + imageUrl + objectKey + TTL
     * @since 2026-05
     */
    @PostMapping("/presigned")
    public ResponseEntity<IotPresignedUrlResponse> issuePresignedUrl(
            @Valid @RequestBody final IotPresignedUrlRequest request
    ) {
        final IssueIotMediaUploadUrlResult result = this.issueIotMediaUploadUrl.issue(
                new IssueIotMediaUploadUrlCommand(request.robotId(), request.contentType()));

        log.info("iot.media.presign.issued robotId={} objectKey={}",
                request.robotId(), result.objectKey());

        return ResponseEntity.ok(new IotPresignedUrlResponse(
                result.uploadUrl(),
                result.imageUrl(),
                result.objectKey(),
                result.expiresIn()));
    }
}
