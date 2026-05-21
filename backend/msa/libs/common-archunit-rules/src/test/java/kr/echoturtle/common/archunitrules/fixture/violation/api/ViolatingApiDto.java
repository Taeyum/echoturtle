package kr.echoturtle.common.archunitrules.fixture.violation.api;

/**
 * 계층형 아키텍처 위반 테스트용 api fixture 클래스.
 *
 * <p>infrastructure 계층이 이 클래스에 의존하면 계층 위반이 발생한다.</p>
 */
public class ViolatingApiDto {

    private final String value;

    public ViolatingApiDto(String value) {
        this.value = value;
    }

    public String getValue() {
        return this.value;
    }
}
