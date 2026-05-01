package kr.echoturtle.monolithicapp.user.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;

/**
 * 관리자 role 변경 명령을 트랜잭션 범위에서 직렬화한다.
 *
 * <p>PostgreSQL {@code pg_advisory_xact_lock(bigint)} 를 호출하여 동일한 lock key 로
 * 진입하는 모든 role 변경 트랜잭션을 순차 직렬화한다. lock 은 트랜잭션 종료 시 자동 해제된다.</p>
 *
 * <p>이 컴포넌트는 infrastructure 계층에만 위치하며 application 계층에 신규 의존을 만들지 않는다.
 * application 계층의 {@code UserAdminServiceImpl} 이 이 컴포넌트를 주입받아 사용한다.</p>
 *
 * @since 2026-04-30
 */
@Repository
@RequiredArgsConstructor
public class UserAdminLockRepository {

    /**
     * role 변경 명령 직렬화에 사용하는 advisory lock 키.
     *
     * <p>프로젝트 코드(205) + 일정 코드(991) + 시퀀스(001) 조합으로 충돌 가능성을 줄인다.</p>
     */
    private static final long ROLE_CHANGE_LOCK_KEY = 205_991_001L;

    private final JdbcTemplate jdbcTemplate;

    /**
     * 현재 트랜잭션 범위에서 role 변경 advisory lock 을 획득한다.
     *
     * <p>{@code pg_advisory_xact_lock} 은 blocking 함수이므로 동일 key 로 진입한
     * 다른 트랜잭션이 완료될 때까지 대기한다. 트랜잭션 커밋/롤백 시 lock 이 자동 해제된다.</p>
     *
     * <p>반드시 활성 트랜잭션 안에서 호출해야 한다. 트랜잭션 밖에서 호출하면
     * lock 이 즉시 해제되어 직렬화 효과가 없다.</p>
     *
     * @throws org.springframework.dao.DataAccessException JDBC 호출 실패 시
     */
    public void lockRoleChange() {
        this.jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement ps = connection.prepareStatement("select pg_advisory_xact_lock(?)")) {
                ps.setLong(1, ROLE_CHANGE_LOCK_KEY);
                ps.execute();
            }
            return null;
        });
    }
}
