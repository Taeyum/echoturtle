# Auth HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [auth-test.local.http](auth-test.local.http) | 로컬 전용 | 테스트 JWT 발급/토큰 변수 제거 |
| [auth-test.example.http](auth-test.example.http) | 공유 예시 | 테스트 JWT 발급 예시 |
| [auth.http](auth.http) | 인증 | OAuth callback, refresh, logout, guest claim |

## 토큰 변수

| 변수 | 의미 |
|---|---|
| `accessToken` | 현재 테스트 사용자 토큰. 다른 도메인 HTTP 파일에서 공통 사용 |
| `userAccessToken` | USER 권한 검증용 토큰 |
| `superAdminAccessToken` | SUPER_ADMIN 권한 검증용 토큰 |

## 권장 흐름

1. [auth-test.local.http](auth-test.local.http)에서 USER 또는 SUPER_ADMIN 토큰을 발급합니다.
2. 다른 도메인 파일의 `Authorization: Bearer {{accessToken}}` 요청을 실행합니다.
3. 테스트 토큰을 지우려면 `저장된 테스트 JWT 변수 제거` 요청을 실행합니다.
