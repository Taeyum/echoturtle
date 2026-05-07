package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import java.time.Duration;

/**
 * Web Push 발송 결과 value object.
 *
 * <p>HTTP status code, reason phrase, latency 를 담는다.
 * 201 / 202 를 성공으로 판정하며, 나머지 코드는 실패 분기로 처리된다.</p>
 *
 * @since 2026-05-07
 */
public record WebPushSendResult(int statusCode, String reasonPhrase, Duration latency) {

    /**
     * 발송이 성공 (201 Created 또는 202 Accepted) 인지 반환한다.
     *
     * @return 201 또는 202 이면 true
     */
    public boolean isSuccess() {
        return this.statusCode == 201 || this.statusCode == 202;
    }
}
