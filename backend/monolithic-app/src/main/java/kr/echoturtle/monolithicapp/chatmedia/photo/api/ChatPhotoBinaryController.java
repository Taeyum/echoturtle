package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 사진 binary 스트림 relay REST Controller.
 *
 * <p>MinIO(S3)를 외부에 노출하지 않고 백엔드가 권한 검증 후 InputStream 을 클라이언트에 relay 한다.
 * 인증된 사용자 전용이며, PARTICIPANTS_ONLY 사진은 레이드 참여자만 접근할 수 있다.</p>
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

    /**
     * 레이드 사진의 binary 스트림을 반환한다.
     *
     * <p>인증되지 않은 요청은 SecurityConfig 에 의해 401 로 처리된다.
     * 사진 미존재 시 404, 참여자 한정 사진에 비참여자 접근 시 403을 반환한다.</p>
     *
     * @param raidId       사진이 속한 레이드 ID
     * @param photoId      조회할 사진 ID
     * @param rawPrincipal 인증 principal — {@link UserPrincipal} 이어야 한다
     * @return 사진 binary 스트림 응답 (200 OK)
     * @throws BusinessException GuestPrincipal 이거나 인증 정보 없음 시 (HTTP 403)
     * @since 2026-04-26
     */
    @GetMapping
    public ResponseEntity<InputStreamResource> fetchBinary(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }

        final PhotoBinary binary = this.photoBinaryService.fetchBinary(raidId, photoId, principal.userId());

        final HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(
                CacheControl.maxAge(CACHE_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePrivate().getHeaderValue()
        );
        headers.setETag(binary.etag());

        log.debug("사진 binary relay 응답 — photoId={}, raidId={}", photoId, raidId);

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .body(new InputStreamResource(binary.stream()));
    }
}
