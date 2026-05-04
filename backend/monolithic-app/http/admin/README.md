# Admin HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [user-admin.http](user-admin.http) | 사용자 관리자 | 이메일 사용자 검색, USER 권한 거부, 미인증 거부 |

## 인증

- [../auth/auth-test.local.http](../auth/auth-test.local.http)에서 SUPER_ADMIN 토큰을 먼저 발급합니다.
- 관리자 API는 JWT claim뿐 아니라 DB 현재 role도 다시 검증합니다.
