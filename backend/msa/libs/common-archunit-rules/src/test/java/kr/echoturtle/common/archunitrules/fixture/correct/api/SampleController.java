package kr.echoturtle.common.archunitrules.fixture.correct.api;

import kr.echoturtle.common.archunitrules.fixture.correct.application.SampleService;

/**
 * 계층형 아키텍처 테스트용 api fixture 클래스.
 *
 * <p>api 계층은 application 계층에 의존하므로 올바른 계층 구조를 만족한다.</p>
 */
public class SampleController {

    private final SampleService sampleService;

    public SampleController(SampleService sampleService) {
        this.sampleService = sampleService;
    }
}
