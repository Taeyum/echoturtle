package kr.echoturtle.common.archunitrules.fixture.correct.infrastructure;

import kr.echoturtle.common.archunitrules.fixture.correct.domain.SampleEntity;

/**
 * 계층형 아키텍처 테스트용 infrastructure fixture 클래스.
 *
 * <p>infrastructure 계층은 domain 계층에 의존하므로 올바른 계층 구조를 만족한다.</p>
 */
public class SampleRepository {

    public SampleEntity findById(String id) {
        return new SampleEntity(id);
    }
}
