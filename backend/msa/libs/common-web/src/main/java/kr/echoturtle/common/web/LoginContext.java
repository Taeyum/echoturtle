package kr.echoturtle.common.web;

/**
 * 401/403 응답에 포함하여 클라이언트가 로그인 후 복귀할 컨텍스트를 안내한다.
 *
 * <p>FE 가 로그인 redirect 후 적절한 화면으로 복귀할 수 있도록
 * ProblemDetail extension field 로 함께 노출한다.</p>
 *
 * <p>주의: {@link #fromRequestUri(String)} 의 URL 매핑 규칙은 monolithic-app 의 URL 구조에 의존한다.
 * 본 메서드는 후속 auth-service 추출 시점에 해당 service 로 이전 예정이며,
 * 그 때 strategy 패턴 (@FunctionalInterface) 으로 일반화한다.</p>
 *
 * @since 2026-04-26
 */
public enum LoginContext {

    /** 레이드(예약) 화면으로 복귀한다. */
    RESERVATION,

    /** 채팅 화면으로 복귀한다. */
    CHAT,

    /** 사진 화면으로 복귀한다. */
    PHOTO,

    /** 내 정보 화면으로 복귀한다. */
    MYINFO,

    /** 내 거북이 화면으로 복귀한다. */
    MYTURTLE,

    /** 랭킹 화면으로 복귀한다. */
    RANKING,

    /** 워크인 화면으로 복귀한다. */
    WALK_IN,

    /** QR 인증 화면으로 복귀한다. */
    QR_VERIFY,

    /** 공유 카드 화면으로 복귀한다. */
    SHARE_CARD,

    /** 홈 화면으로 복귀한다. (기본값) */
    HOME;

    /**
     * 요청 URI prefix 에 따라 LoginContext 를 추론한다.
     *
     * <p>매칭 규칙은 더 구체적인 경로를 먼저 검사하여 오탐을 방지한다.
     * 매칭되는 경로가 없으면 {@link #HOME} 을 반환한다.</p>
     *
     * @param requestUri 요청 경로 (예: {@code /api/v1/raids/.../chat})
     * @return 추론된 LoginContext; requestUri 가 {@code null} 이면 {@link #HOME}
     */
    public static LoginContext fromRequestUri(final String requestUri) {
        if (requestUri == null) {
            return HOME;
        }
        if (requestUri.contains("/chat")) {
            return CHAT;
        }
        if (requestUri.contains("/photos")) {
            return PHOTO;
        }
        if (requestUri.contains("/me")) {
            return MYINFO;
        }
        if (requestUri.contains("/turtles")) {
            return MYTURTLE;
        }
        if (requestUri.contains("/ranking")) {
            return RANKING;
        }
        if (requestUri.contains("/walk-in")) {
            return WALK_IN;
        }
        if (requestUri.contains("/verify")) {
            return QR_VERIFY;
        }
        if (requestUri.contains("/share")) {
            return SHARE_CARD;
        }
        if (requestUri.contains("/raids")) {
            return RESERVATION;
        }
        return HOME;
    }
}
