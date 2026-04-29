package kr.echoturtle.monolithicapp.common.security;

import java.util.Locale;
import java.util.Set;

/**
 * 내부 신뢰 헤더 상수를 정의한다.
 *
 * <p>이 헤더들은 게이트웨이 또는 내부 인프라가 발급하는 신뢰 컨텍스트 헤더로,
 * 외부 클라이언트가 위조 주입하는 것을 방지하기 위해 진입 시 제거된다.</p>
 *
 * <p>비교 시 HTTP 헤더의 case-insensitive 특성을 반영하여
 * {@link #containsIgnoreCase(String)} 메서드를 사용한다.</p>
 *
 * @since 2026-04-29
 */
public final class TrustedHeaders {

    /** 인증된 사용자 식별자 헤더. */
    public static final String X_USER_ID = "X-User-Id";

    /** 인증된 사용자 역할 헤더. */
    public static final String X_USER_ROLE = "X-User-Role";

    /** 계정 상태 헤더. */
    public static final String X_ACCOUNT_STATE = "X-Account-State";

    /** 게스트 세션 식별자 헤더. */
    public static final String X_GUEST_ID = "X-Guest-Id";

    /**
     * stripping 대상 신뢰 헤더 전체 집합.
     *
     * <p>대소문자 원형 보관. 비교 시 {@link #containsIgnoreCase(String)}을 사용한다.</p>
     */
    public static final Set<String> ALL = Set.of(
            X_USER_ID,
            X_USER_ROLE,
            X_ACCOUNT_STATE,
            X_GUEST_ID
    );

    private TrustedHeaders() {
        /* utility class */
    }

    /**
     * 주어진 헤더 이름이 신뢰 헤더 집합에 포함되는지 case-insensitive로 판별한다.
     *
     * @param headerName 헤더 이름
     * @return 신뢰 헤더이면 {@code true}
     */
    public static boolean containsIgnoreCase(final String headerName) {
        if (headerName == null) {
            return false;
        }
        final String normalized = headerName.toLowerCase(Locale.ROOT);
        return ALL.stream()
                .anyMatch(trusted -> trusted.toLowerCase(Locale.ROOT).equals(normalized));
    }
}
