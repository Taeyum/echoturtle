# Notification HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [notification.http](notification.http) | 알림 | 알림 조회, 읽음 처리, 전체 읽음, 알림 설정 조회/수정 |

## 요청 구분

| 구분 | 요청 |
|---|---|
| 조회 | inbox, unread filter, unread-count, notification-preferences |
| 수정 | notification-preferences patch, deprecated notifications alias |
| 읽음 처리 | 단건 읽음, 전체 읽음 |
| 실패 케이스 | 잘못된 filter, 잘못된 size, read-all rate limit |
