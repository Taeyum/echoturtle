package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.application.PhotoPermissionQueryService;
import kr.echoturtle.engagement.application.dto.PhotoPermissionSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * chat-media-service 등 cross-service 가 호출하는 사진 권한 internal endpoint.
 *
 * <p>{@code GET /internal/raids/{raidId}/photo-permission?userId={uid}} 가 응답하는 snapshot 은
 * chat-media-service 의 {@code RaidPhotoPermissionAdapter} fallback path 에서 사용된다.</p>
 *
 * <p>SecurityConfig 의 {@code /internal/raids/**} permitAll 매처로 cross-service 호출을 허용한다.
 * gateway 는 외부 ingress 에서 {@code /internal/**} 를 차단해야 한다.</p>
 *
 * @since 2026-05-21
 */
@RestController
@RequestMapping("/internal/raids")
@RequiredArgsConstructor
public class PhotoPermissionInternalController {

    private final PhotoPermissionQueryService photoPermissionQueryService;

    /**
     * 사진 업로드 권한 결정에 필요한 host/participant snapshot 을 반환한다.
     *
     * @param raidId 레이드 ID
     * @param userId 요청자 사용자 ID
     * @return host/participant snapshot — raid 미존재 시 404 (ENG_001)
     * @since 2026-05-21
     */
    @GetMapping("/{raidId}/photo-permission")
    public ResponseEntity<PhotoPermissionResponse> getPhotoPermission(
            @PathVariable final UUID raidId,
            @RequestParam final UUID userId) {
        final PhotoPermissionSnapshot snapshot = this.photoPermissionQueryService
                .findSnapshot(raidId, userId);
        return ResponseEntity.ok(
                new PhotoPermissionResponse(snapshot.hostUserId(), snapshot.participant()));
    }

    /**
     * 사진 권한 snapshot 응답.
     *
     * @param hostUserId  레이드 주최자 ID
     * @param participant 요청자의 활성 참여자 여부
     * @since 2026-05-21
     */
    public record PhotoPermissionResponse(UUID hostUserId, boolean participant) {}
}
