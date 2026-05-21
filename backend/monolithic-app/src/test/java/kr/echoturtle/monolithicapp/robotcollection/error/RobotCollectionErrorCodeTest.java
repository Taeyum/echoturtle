package kr.echoturtle.monolithicapp.robotcollection.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * {@link RobotCollectionErrorCode} 매핑 단위 테스트.
 *
 * <p>각 enum 상수의 HTTP status·code·message가 의도한 분류와 일치하는지 검증한다.
 * 특히 {@code RCL_002}는 query parameter 형식 위반이므로 400으로 응답해야 한다.</p>
 *
 * @since 2026-04-26
 */
class RobotCollectionErrorCodeTest {

    @Test
    @DisplayName("RCL_001은 존재하지 않는 레이드를 의미하며 404로 응답한다")
    void rcl001_isNotFound() {
        assertThat(RobotCollectionErrorCode.RCL_001.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(RobotCollectionErrorCode.RCL_001.code()).isEqualTo("RCL_001");
        assertThat(RobotCollectionErrorCode.RCL_001.message()).isNotBlank();
    }

    @Test
    @DisplayName("RCL_002 (bbox 형식 위반)은 query parameter 형식 카테고리이므로 400으로 응답한다")
    void rcl002_isBadRequest() {
        assertThat(RobotCollectionErrorCode.RCL_002.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(RobotCollectionErrorCode.RCL_002.code()).isEqualTo("RCL_002");
        assertThat(RobotCollectionErrorCode.RCL_002.message()).isNotBlank();
    }

    @Test
    @DisplayName("RCL_003은 히트맵 데이터 부재를 의미하며 404로 응답한다")
    void rcl003_isNotFound() {
        assertThat(RobotCollectionErrorCode.RCL_003.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(RobotCollectionErrorCode.RCL_003.code()).isEqualTo("RCL_003");
    }

    @Test
    @DisplayName("RCL_004 (지원하지 않는 쓰레기 유형)은 400으로 응답한다")
    void rcl004_isBadRequest() {
        assertThat(RobotCollectionErrorCode.RCL_004.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(RobotCollectionErrorCode.RCL_004.code()).isEqualTo("RCL_004");
    }
}
