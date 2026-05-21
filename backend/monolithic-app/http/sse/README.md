# SSE HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [sse-ticket.http](sse-ticket.http) | Ticket 발급/검증 | 정상 발급, raidId 누락, 인증 없음, 다른 raid 발급 |

## Notes

- 모든 Ticket 발급 요청은 인증(`Authorization: Bearer`)이 필요하다.
- `raidId` 필드가 누락되면 400 Bad Request를 반환한다.
- 발급된 ticket의 TTL은 10초이며, 1회 소비 후 즉시 삭제된다.
- 발급받은 ticket은 SSE 구독 endpoint(`GET /api/v1/sse/subscribe?ticket=...`)의 쿼리 파라미터로 사용한다. 실제 구독 요청은 후속 작업에서 추가 예정이다.
