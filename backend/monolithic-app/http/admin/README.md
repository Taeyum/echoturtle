# Admin HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [user-admin.http](user-admin.http) | 사용자 관리자 API | 사용자 이메일 검색, USER 권한 거부 확인, 미인증 거부 확인, 사용자 role 변경/원복 |

## Auth

- [../auth/auth-test.local.http](../auth/auth-test.local.http) 또는 [../auth/auth-test.example.http](../auth/auth-test.example.http)에서 `SUPER_ADMIN` 토큰을 먼저 발급한다.
- 관리자 API는 JWT role claim만 믿지 않고 DB의 현재 role도 다시 검증한다.
