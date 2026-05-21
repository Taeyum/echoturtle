package kr.echoturtle.monolithicapp.home.domain.motto;

/**
 * 홈 활성 화면 문구 템플릿.
 *
 * @since 2026-04-25
 */
public enum MottoTemplate {

    LOW_ACTIVITY("오늘 거북이가 %d개의 쓰레기와 싸우는 중이에요."),
    HIGH_ACTIVITY("오늘 벌써 %d개의 쓰레기를 수거했어요!"),
    EVENING_HOPE("저녁 %d시, 오늘의 수거 %d개를 함께 마무리해요."),
    ACTIVE_RAID("지금 %d명이 함께 레이드에 참여 중이에요.");

    private final String pattern;

    MottoTemplate(final String pattern) {
        this.pattern = pattern;
    }

    public String format(final Object... args) {
        return String.format(this.pattern, args);
    }
}
