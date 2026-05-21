package kr.echoturtle.monolithicapp.user.domain;

import kr.echoturtle.monolithicapp.user.dto.UserResponse;

/**
 * OAuth 흐름에서 사용자 생성/승격/재로그인 결과를 표현하는 sealed interface.
 *
 * <p>OAuth 콜백 처리 시 다음 세 결과 중 하나를 반환한다.
 * 호출자는 switch pattern matching 으로 exhaustive 하게 처리해야 한다.
 * default 분기를 사용하면 새 variant 추가 시 컴파일러가 누락을 감지하지 못하므로 금지한다.</p>
 *
 * <ul>
 *   <li>{@link NewlyCreated} — 신규 등록 회원 row가 이번 호출에서 생성됨</li>
 *   <li>{@link PromotedFromGuest} — 기존 게스트가 이번 호출에서 등록 회원으로 승격됨</li>
 *   <li>{@link LoggedInExisting} — 이미 존재하는 등록 회원의 재로그인</li>
 * </ul>
 *
 * @since 2026-04-25
 */
public sealed interface UserCreationOutcome
        permits UserCreationOutcome.NewlyCreated,
                UserCreationOutcome.PromotedFromGuest,
                UserCreationOutcome.LoggedInExisting {

    /**
     * 결과와 연관된 사용자 응답을 반환한다.
     *
     * @return 처리된 사용자 응답
     */
    UserResponse user();

    /**
     * 이번 호출에서 신규 등록 회원 row가 생성된 결과.
     *
     * @param user 생성된 사용자 응답
     */
    record NewlyCreated(UserResponse user) implements UserCreationOutcome {}

    /**
     * 이번 호출에서 게스트가 등록 회원으로 승격된 결과.
     *
     * @param user 승격된 사용자 응답
     */
    record PromotedFromGuest(UserResponse user) implements UserCreationOutcome {}

    /**
     * 이미 존재하는 등록 회원이 재로그인한 결과.
     *
     * @param user 기존 사용자 응답
     */
    record LoggedInExisting(UserResponse user) implements UserCreationOutcome {}
}
