package kr.echoturtle.chatmedia.infrastructure.projection;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * 채팅 메시지 발신자 닉네임 fallback 헬퍼.
 *
 * <p>FE contract 상 {@code senderNickname} 은 non-null 을 보장해야 한다.
 * user-service lookup 실패 또는 닉네임 미설정 시 {@code 사용자-{userId 앞 8자리}} 형태의
 * 임시 표시값을 반환하여 채팅 UI 표시를 보장한다.</p>
 *
 * @since 2026-05-19
 */
public final class NicknameFallbackResolver {

    private static final String FALLBACK_PREFIX = "사용자-";

    private NicknameFallbackResolver() {
    }

    /**
     * rawNickname 이 null 또는 blank 이면 임시 표시값을 반환하고, 정상값이면 그대로 반환한다.
     *
     * <p>임시 표시값 형식: {@code 사용자-{senderId.toString().substring(0, 8)}}</p>
     *
     * @param senderId    발신자 사용자 ID (임시값 생성에 사용)
     * @param rawNickname user-service 로부터 조회한 닉네임 (null 또는 blank 허용)
     * @return non-null 닉네임 문자열
     * @since 2026-05-19
     */
    public static String resolve(final UUID senderId, @Nullable final String rawNickname) {
        if (rawNickname == null || rawNickname.isBlank()) {
            return FALLBACK_PREFIX + senderId.toString().substring(0, 8);
        }
        return rawNickname;
    }
}
