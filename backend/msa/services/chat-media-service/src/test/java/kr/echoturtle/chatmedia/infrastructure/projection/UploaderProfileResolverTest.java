package kr.echoturtle.chatmedia.infrastructure.projection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * UploaderProfileResolver 단위 테스트.
 *
 * @since 2026-05-13
 */
@DisplayName("UploaderProfileResolver")
class UploaderProfileResolverTest {

    private final UploaderProfileProjectionRepository projectionRepository =
            mock(UploaderProfileProjectionRepository.class);
    private final UserServiceInternalClient userServiceInternalClient = mock(UserServiceInternalClient.class);
    private final UploaderProfileResolver resolver =
            new UploaderProfileResolver(this.projectionRepository, this.userServiceInternalClient);

    @Test
    @DisplayName("projection hit 은 snapshot 으로 반환한다")
    void resolveAll_projectionHit_returnsSnapshot() {
        final UUID userId = UUID.randomUUID();
        final UploaderProfileProjection projection = UploaderProfileProjection.builder()
                .id(UUID.randomUUID().toString())
                .userId(userId)
                .nickname("tester")
                .profileImageUrl("https://image")
                .version(2L)
                .build();
        given(this.projectionRepository.findAllByUserIdIn(List.of(userId)))
                .willReturn(List.of(projection));

        final Map<UUID, UploaderProfileSnapshot> result = this.resolver.resolveAll(List.of(userId));

        assertThat(result.get(userId).nickname()).isEqualTo("tester");
        assertThat(result.get(userId).profileImageUrl()).isEqualTo("https://image");
    }

    @Test
    @DisplayName("projection miss + fallback 실패는 알 수 없음 snapshot 을 채운다")
    void resolveAll_allSourcesMiss_returnsFallbackSnapshot() {
        final UUID userId = UUID.randomUUID();
        given(this.projectionRepository.findAllByUserIdIn(List.of(userId))).willReturn(List.of());
        given(this.userServiceInternalClient.findAllByIdIn(List.of(userId))).willReturn(List.of());

        final Map<UUID, UploaderProfileSnapshot> result = this.resolver.resolveAll(List.of(userId));

        assertThat(result.get(userId).nickname()).isEqualTo("알 수 없음");
        assertThat(result.get(userId).profileImageUrl()).isNull();
    }
}
