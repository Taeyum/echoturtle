package kr.echoturtle.user.arch;

import java.util.Arrays;
import java.util.List;
import kr.echoturtle.user.domain.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UserRole enum 상수 가드 테스트.
 *
 * <p>UserRole enum 이 USER / ADMIN / SUPER_ADMIN 3종만 포함하는지 검증한다.
 * ADR-970 에 따라 3-tier 역할 모델이 재도입되었다.
 * 신규 role 추가는 별도 ADR + Flyway 마이그레이션 + 본 테스트 갱신 세트로 진행한다.</p>
 *
 * @since 2026-05-16
 */
class UserRoleArchTest {

    /**
     * UserRole enum 상수가 USER, ADMIN, SUPER_ADMIN 3종만 존재하는지 검증한다.
     *
     * <p>추가 상수가 enum 에 포함되면 본 테스트가 실패한다.
     * role 추가·변경은 별도 ADR + Flyway 마이그레이션 + 본 테스트 갱신 세트로 진행한다.</p>
     */
    @Test
    @DisplayName("UserRole enum 은 USER, ADMIN, SUPER_ADMIN 3종만 포함한다")
    void userRole_shouldContainExactlyThreeRoles() {
        final List<String> names = Arrays.stream(UserRole.values())
            .map(Enum::name)
            .toList();

        assertThat(names).containsExactlyInAnyOrder("USER", "ADMIN", "SUPER_ADMIN");
    }
}
