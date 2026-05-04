# MyPage HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [read.http](read.http) | 조회 | 내 정보 조회, legacy alias |
| [update.http](update.http) | 수정 | 프로필/닉네임 수정, legacy/호환 alias |
| [settings.http](settings.http) | 설정 | 알림 설정 변경 |
| [deactivate.http](deactivate.http) | 탈퇴/비활성화 | 회원 탈퇴, legacy alias, 탈퇴 요청 생성 |

## 요청 구분

| 구분 | 요청 |
|---|---|
| 조회 | `GET /api/v1/users/me`, `GET /users/me` |
| 수정 | `PATCH /api/v1/users/me`, `PATCH /users/me`, `PATCH /api/v1/users/me/profile` |
| 설정 | `PATCH /api/v1/users/me/notification-preferences` |
| 탈퇴 | `DELETE /api/v1/users/me`, `DELETE /users/me`, `POST /api/v1/users/me/deactivation-requests` |

## 인증

- 모든 요청은 `Authorization: Bearer {{accessToken}}`을 사용합니다.
