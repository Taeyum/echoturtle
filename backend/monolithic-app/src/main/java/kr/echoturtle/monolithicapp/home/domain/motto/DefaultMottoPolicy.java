package kr.echoturtle.monolithicapp.home.domain.motto;

import org.springframework.stereotype.Component;

/**
 * 기본 홈 활성 화면 문구 정책.
 *
 * @since 2026-04-25
 */
@Component
public class DefaultMottoPolicy implements MottoPolicy {

    private static final long HIGH_ACTIVITY_THRESHOLD = 100L;

    @Override
    public String generate(final MottoContext context) {
        final int hour = context.now().getHour();
        if (context.raidVerifiedParticipants() > 0) {
            return MottoTemplate.ACTIVE_RAID.format(context.raidVerifiedParticipants());
        }
        if (hour >= 18) {
            return MottoTemplate.EVENING_HOPE.format(hour, context.todayCollectedCount());
        }
        if (context.todayCollectedCount() >= HIGH_ACTIVITY_THRESHOLD) {
            return MottoTemplate.HIGH_ACTIVITY.format(context.todayCollectedCount());
        }
        return MottoTemplate.LOW_ACTIVITY.format(context.todayCollectedCount());
    }
}
