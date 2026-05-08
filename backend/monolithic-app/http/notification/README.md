# Notification HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [notification.http](notification.http) | 알림 | inbox 목록, unread count, 단건 읽음, 전체 읽음, 알림 생성, 알림 설정 조회/수정, invalid/rate-limit 케이스 |
| [notification-create.http](notification-create.http) | 알림 생성 | SUPER_ADMIN 수동 알림 생성, dedup 중복 확인 |

## Notes

- 모든 요청은 인증이 필요하다.
- 쓰기 요청은 `Origin: {{origin}}`을 포함한다.
- 알림 설정 canonical endpoint는 `GET/PATCH /api/v1/users/me/notification-preferences`다.
- `PATCH /api/v1/users/me/notifications`는 deprecated alias다.
- 수동 알림 생성은 `POST /api/v1/admin/notifications`이며 SUPER_ADMIN 인증이 필요하다.
