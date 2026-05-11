package kr.echoturtle.common.archunitrules.fixture.correct.domain;

/**
 * 계층형 아키텍처 테스트용 도메인 fixture 클래스.
 *
 * <p>다른 계층에 의존하지 않아 올바른 계층 구조를 만족한다.</p>
 */
public class SampleEntity {

    private final String id;

    public SampleEntity(String id) {
        this.id = id;
    }

    public String getId() {
        return this.id;
    }
}
