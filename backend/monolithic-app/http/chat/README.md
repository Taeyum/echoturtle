# Chat HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [chat-media.http](chat-media.http) | 채팅/사진 | 메시지 목록, 메시지 전송, 사진 presigned 발급, 사진 confirm, 갤러리, binary relay |

## Notes

- 메시지 목록과 공개 사진 갤러리는 공개 조회가 가능하다.
- 메시지 전송, 사진 presigned 발급, 사진 confirm, binary relay는 인증이 필요하다.
- 사진 presigned 요청은 `contentType`과 `visibility`가 필수다. `visibility`는 `PUBLIC` 또는 `RAID_ONLY`다.
- WebSocket/STOMP는 `.http`에서 완전 검증하기 어렵기 때문에 `chat-media.http`에 접속 정보만 남겼다.
