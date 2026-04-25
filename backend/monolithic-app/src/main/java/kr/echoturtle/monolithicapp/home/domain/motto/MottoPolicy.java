package kr.echoturtle.monolithicapp.home.domain.motto;

import java.time.LocalDateTime;

/**
 * 홈 활성 화면 문구 생성 정책.
 *
 * @since 2026-04-25
 */
public interface MottoPolicy {

    String generate(MottoContext context);

    record MottoContext(long todayCollectedCount, long raidVerifiedParticipants, LocalDateTime now) {
    }
}
