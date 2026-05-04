# MyPage HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [read.http](read.http) | 조회 | `GET /api/v1/users/me`, `GET /users/me` |
| [update.http](update.http) | 수정 | `PATCH /api/v1/users/me`, `PATCH /users/me` |
| [settings.http](settings.http) | 알림 설정 | `GET/PATCH /api/v1/users/me/notification-preferences`, `PATCH /api/v1/users/me/notifications` |
| [deactivate.http](deactivate.http) | 탈퇴 | `DELETE /api/v1/users/me`, `DELETE /users/me` |

## Notes

- `PATCH /api/v1/users/me/profile`과 `POST /api/v1/users/me/deactivation-requests`는 현재 백엔드 매핑에 없어서 제거했다.
- 모든 요청은 `Authorization: Bearer {{accessToken}}`이 필요하다.
