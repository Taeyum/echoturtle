package kr.echoturtle.monolithicapp.common.security;

import java.util.UUID;

/**
 * 인증된 행위자 (사용자 또는 게스트) 공통 계약.
 *
 * <p>Spring Security SecurityContext에 Principal로 적재되며,
 * 컨트롤러 레이어에서 {@code switch (actor)} pattern matching으로
 * 다형 처리한다 (exhaustiveness 컴파일 타임 보장).</p>
 *
 * <p>새로운 principal 타입 추가 시 {@code permits} 절과 {@code switch} 분기를
 * 반드시 갱신해야 하며, 미갱신 시 컴파일 에러로 감지된다.</p>
 *
 * @since 2026-04-25
 */
public sealed interface AuthenticatedActor
        permits UserPrincipal, GuestPrincipal {

    /**
     * 행위자의 사용자 ID를 반환한다.
     *
     * @return users 테이블 PK
     */
    UUID userId();
}
