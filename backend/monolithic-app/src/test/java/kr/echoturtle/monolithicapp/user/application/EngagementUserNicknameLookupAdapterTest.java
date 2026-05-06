package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class EngagementUserNicknameLookupAdapterTest {

    private final UserService userService = mock(UserService.class);
    private final EngagementUserNicknameLookupAdapter adapter = new EngagementUserNicknameLookupAdapter(this.userService);

    @Test
    @DisplayName("사용자 조회 결과에서 nickname이 있는 사용자만 map으로 반환한다")
    void findNicknamesByUserIds_mapsNicknameOnly() {
        final UUID namedUserId = UUID.randomUUID();
        final UUID anonymousUserId = UUID.randomUUID();
        given(this.userService.findByIdIn(List.of(namedUserId, anonymousUserId))).willReturn(Map.of(
                namedUserId, user(namedUserId, "tester"),
                anonymousUserId, user(anonymousUserId, null)
        ));

        final Map<UUID, String> result = this.adapter.findNicknamesByUserIds(List.of(namedUserId, anonymousUserId));

        assertThat(result).containsExactly(Map.entry(namedUserId, "tester"));
    }

    @Test
    @DisplayName("조회 대상이 비어 있으면 빈 map을 반환한다")
    void findNicknamesByUserIds_emptyInput_returnsEmptyMap() {
        final Map<UUID, String> result = this.adapter.findNicknamesByUserIds(List.of());

        assertThat(result).isEmpty();
    }

    private static UserResponse user(final UUID userId, final String nickname) {
        return new UserResponse(
                userId,
                "REGISTERED",
                "USER",
                null,
                "user@example.com",
                nickname,
                null,
                null,
                null,
                null,
                null
        );
    }
}
