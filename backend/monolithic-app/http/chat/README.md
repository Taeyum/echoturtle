# Chat / Media HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [chat-media.http](chat-media.http) | 채팅/사진 | 메시지 목록, 메시지 전송, presigned URL, 사진 확정, 갤러리, binary relay |

## 요청 구분

| 구분 | 요청 |
|---|---|
| 조회 | 메시지 목록, 사진 갤러리, photo binary |
| 생성 | 채팅 메시지 전송, presigned URL 발급 |
| 수정/확정 | presigned URL refresh, 사진 업로드 confirm |
| WebSocket | 파일 내 wscat 예시 참고 |

## 인증

- 조회 일부는 공개입니다.
- 쓰기 요청과 RAID_ONLY 사진 접근은 `{{accessToken}}`이 필요할 수 있습니다.
- 쓰기 요청은 `Origin: {{origin}}`을 포함합니다.
