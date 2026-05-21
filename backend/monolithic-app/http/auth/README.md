# Auth HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [auth-test.local.http](auth-test.local.http) | 로컬 전용 | 테스트 JWT 발급, 토큰 변수 저장/삭제 |
| [auth-test.example.http](auth-test.example.http) | 공유 예시 | 테스트 JWT 발급 예시 |
| [auth.http](auth.http) | 실제 인증 | OAuth callback, refresh cookie 기반 access token 재발급, logout, guest claim |

## Token Variables

| Variable | Purpose |
|---|---|
| `accessToken` | 일반 API에서 공통으로 쓰는 access token |
| `userAccessToken` | USER 권한 검증용 access token |
| `superAdminAccessToken` | SUPER_ADMIN 권한 검증용 access token |

## Recommended Flow

1. [auth-test.local.http](auth-test.local.http)에서 필요한 role의 테스트 JWT를 발급한다.
2. 다른 도메인 `.http` 파일에서 `Authorization: Bearer {{accessToken}}` 요청을 실행한다.
3. `refresh`와 `logout`은 request body가 아니라 `REFRESH_TOKEN` cookie를 사용한다.
