package kr.echoturtle.common.archunitrules.fixture.violation.infrastructure;

import kr.echoturtle.common.archunitrules.fixture.violation.api.ViolatingApiDto;

/**
 * 계층형 아키텍처 위반 테스트용 infrastructure fixture 클래스.
 *
 * <p>infrastructure 계층이 api 계층({@link ViolatingApiDto})에 의존하여
 * 계층 의존성 방향 규칙을 위반한다.</p>
 *
 * <p>이 클래스는 테스트에서 위반 감지 검증을 위해 존재한다. 실제 프로덕션 코드에서는
 * 절대 이런 패턴을 사용하지 않는다.</p>
 */
public class ViolatingRepository {

    /**
     * api 계층에 의존하는 위반 메서드 — infrastructure가 api를 참조한다.
     *
     * @return api 계층 DTO 인스턴스
     */
    public ViolatingApiDto getViolatingDto() {
        return new ViolatingApiDto("violation");
    }
}
