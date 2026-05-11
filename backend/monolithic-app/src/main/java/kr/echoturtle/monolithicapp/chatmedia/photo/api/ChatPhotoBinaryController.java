package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 사진 binary 스트림 relay REST Controller.
 *
 * <p>MinIO(S3)를 외부에 노출하지 않고 백엔드가 권한 검증 후 InputStream을 클라이언트에 relay 한다.
 * PUBLIC 사진은 비로그인 사용자도 조회할 수 있고, RAID_ONLY 사진은 레이드 참여자만 접근할 수 있다.</p>
 *
 * @since 2026-04-26
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary")
@RequiredArgsConstructor
public class ChatPhotoBinaryController {

    private static final long CACHE_MAX_AGE_SECONDS = 86_400L;

    private final PhotoBinaryService photoBinaryService;

    @GetMapping
    public ResponseEntity<StreamingResponseBody> fetchBinary(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        final UUID requesterId = rawPrincipal instanceof UserPrincipal principal ? principal.userId() : null;
        final String requesterRole = rawPrincipal instanceof UserPrincipal principal ? principal.role() : null;
        final PhotoBinary binary = this.photoBinaryService.fetchBinary(raidId, photoId, requesterId, requesterRole);

        final HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(
                CacheControl.maxAge(CACHE_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePrivate().getHeaderValue()
        );
        headers.setETag(binary.etag());

        log.debug("사진 binary relay 응답 - photoId={}, raidId={}", photoId, raidId);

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
