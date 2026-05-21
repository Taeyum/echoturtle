package kr.echoturtle.chatmedia.infrastructure.projection;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * RaidPhotoPermissionAdapter 단위 테스트.
 *
 * @since 2026-05-13
 */
@DisplayName("RaidPhotoPermissionAdapter")
class RaidPhotoPermissionAdapterTest {

    private final RaidPhotoPermissionProjectionRepository projectionRepository =
            mock(RaidPhotoPermissionProjectionRepository.class);
    private final EngagementInternalClientAdapter engagementClient = mock(EngagementInternalClientAdapter.class);
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final RaidPhotoPermissionAdapter adapter =
            new RaidPhotoPermissionAdapter(this.projectionRepository, this.engagementClient, this.meterRegistry);

    @Test
    @DisplayName("projection hit 이면 projection 값을 반환한다")
    void resolve_projectionHit_returnsPermission() {
        final UUID raidId = UUID.randomUUID();
        final UUID requesterId = UUID.randomUUID();
        final UUID hostUserId = UUID.randomUUID();
        final RaidPhotoPermissionProjection projection = RaidPhotoPermissionProjection.builder()
                .id(UUID.randomUUID().toString())
                .raidId(raidId)
                .userId(requesterId)
                .hostUserId(hostUserId)
                .participant(true)
                .build();

        given(this.projectionRepository.findByRaidIdAndUserId(raidId, requesterId))
                .willReturn(Optional.of(projection));

        final RaidPhotoPermission result = this.adapter.resolve(raidId, requesterId, "USER");

        assertThat(result.hostUserId()).isEqualTo(hostUserId);
        assertThat(result.participant()).isTrue();
        assertThat(this.meterRegistry.counter("chatmedia.permission.source", "source", "projection").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("projection miss + HTTP fallback 성공이면 fallback 값을 반환한다")
    void resolve_projectionMissFallbackSuccess_returnsPermission() {
        final UUID raidId = UUID.randomUUID();
        final UUID requesterId = UUID.randomUUID();
        final UUID hostUserId = UUID.randomUUID();

        given(this.projectionRepository.findByRaidIdAndUserId(raidId, requesterId))
                .willReturn(Optional.empty());
        given(this.engagementClient.findRaidPermission(raidId, requesterId))
                .willReturn(Optional.of(new EngagementPermissionSnapshot(hostUserId, true)));

        final RaidPhotoPermission result = this.adapter.resolve(raidId, requesterId, "ADMIN");

        assertThat(result.hostUserId()).isEqualTo(hostUserId);
        assertThat(result.admin()).isTrue();
        assertThat(this.meterRegistry.counter("chatmedia.permission.source", "source", "http_fallback").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("projection 과 fallback 이 모두 실패하면 PHOTO_PERMISSION_UNAVAILABLE 예외를 던진다")
    void resolve_allSourcesFail_throwsUnavailable() {
        final UUID raidId = UUID.randomUUID();
        final UUID requesterId = UUID.randomUUID();

        given(this.projectionRepository.findByRaidIdAndUserId(raidId, requesterId))
                .willReturn(Optional.empty());
        given(this.engagementClient.findRaidPermission(raidId, requesterId))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> this.adapter.resolve(raidId, requesterId, "USER"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ChatMediaErrorCode.PHOTO_PERMISSION_UNAVAILABLE));
    }
}
