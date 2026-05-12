# nginx rate-limit 운영 가이드

> Phase 6 #288 — Node-A 호스트 `~/nginx/default.conf`에 `limit_req` 적용 사실 기록. 호스트 nginx config가 git에 없으므로 본 doc이 유일한 git 추적 흔적.

## 적용 사실 (2026-05-12)

| 항목 | 값 |
|---|---|
| Zone | `api_limit` (10MB) |
| Rate | `30r/s` (IP당 초당 30 요청) |
| Burst | `60` (초기 burst 허용) |
| 응답 코드 | `429 Too Many Requests` |
| 적용 위치 | `echoturtle.kr` + `k14c205.p.ssafy.io`의 `/api/` location |
| 제외 위치 | argocd/grafana subdomain (운영 UI false positive 회피), www→apex 301, 정적 자원, WebSocket |

## 현재 nginx config 구조 (호스트 `~/nginx/default.conf`)

### Zone 정의 (line 29-30)
```nginx
# Rate limiting (Phase 6 #288) — IP당 초당 30요청, burst 60. /api/ 위주.
limit_req_zone $binary_remote_addr zone=api_limit:10m rate=30r/s;
limit_req_status 429;
```

### 적용 위치 (line 63 + 105)
```nginx
# echoturtle.kr apex
location /api/ {
    limit_req zone=api_limit burst=60 nodelay;
    proxy_pass http://app:8080;
    ...
}

# k14c205.p.ssafy.io
location /api/ {
    limit_req zone=api_limit burst=60 nodelay;
    proxy_pass http://app:8080;
    ...
}
```

## 백업 위치

```
~/nginx/default.conf.bak.before-ratelimit-20260512
```

## 의도된 동작

| 시나리오 | 결과 |
|---|---|
| 일반 사용자 (페이지 로드 시 ~10-20 요청/초) | ✅ 정상 통과 (burst 60 안에서) |
| 사용자 페이지 새로고침 연타 (~30 요청/초) | ✅ 통과 (rate 30r/s + burst 60) |
| 봇 brute force (~100 요청/초) | ⚠️ 60개까지 burst 통과, 나머지 **429** |
| DDoS 봇넷 (분산 IP) | ❌ 한계 — IP별이라 분산 IP엔 약함 (운영적 cloudflare 등 별도 보호 필요) |

## 검증 방법

### 1. 변경 적용 확인
```bash
docker exec echoturtle-nginx grep "limit_req" /etc/nginx/conf.d/default.conf
# 4줄 grep되어야 정상 (zone 정의 1 + status 1 + location 2)
```

### 2. 정상 응답 확인
```bash
curl -I https://echoturtle.kr   # HTTP/2 200
curl -sI https://echoturtle.kr | grep -i "strict-transport-security"
# max-age=2592000 그대로 박혀있어야 함 (rate-limit과 HSTS는 별개)
```

### 3. rate-limit 발동 확인 (선택)
```bash
# Apache Bench (200요청, 100동시) — 일부 429 보여야 정상
ab -n 200 -c 100 https://echoturtle.kr/api/v1/test 2>&1 | tail -20

# 또는 bash 진짜 동시 호출
for i in $(seq 1 200); do
  curl -s -o /dev/null -w "%{http_code}\n" https://echoturtle.kr/api/v1/test &
done | sort | uniq -c
wait
```
**주의**: 자기 IP만 영향 받음. 1-2초 후 자동 복구.

## 롤백 절차

```bash
# Node-A SSH
cp ~/nginx/default.conf.bak.before-ratelimit-20260512 ~/nginx/default.conf
docker restart echoturtle-nginx
docker ps | grep echoturtle-nginx   # Up 확인
curl -I https://echoturtle.kr        # 200 확인
```

## 조정 가이드

### rate 값 변경
- **더 엄격하게 (10r/s burst 20)**: 봇 차단 강화, 정상 사용자 false positive 위험 증가
- **더 느슨하게 (60r/s burst 120)**: 정상 사용자 영향 0, 봇 차단 약화
- **권장 시작값**: 현재(30r/s burst 60) — 일반 사용 영향 거의 0

### 적용 범위 확장
- 로그인 endpoint 더 엄격하게: 별도 zone(`login_limit`, rate=5r/m)으로 `/api/v1/auth/login`만 적용
- 정적 자원: 보호 의미 적음, 적용 비추천

## 한계와 후속 작업

- **분산 봇넷 약함**: IP별 제한이라 봇넷엔 효과 ↓. Cloudflare/AWS WAF 같은 외부 layer 필요 (Phase 7+)
- **HTTP/2 multiplexing**: 같은 connection의 여러 stream도 같은 IP로 카운트됨 — 의도된 동작
- **운영 UI(argocd/grafana) 보호 없음**: 인증 layer로만 보호 — 의도된 trade-off

## 관련 자료

- `memory/docker_bind_mount_inode_trap.md` — nginx config 변경 시 `sed -i` 후 `docker restart` 필요 (inode 함정)
- `memory/project_hsts_rampup.md` — HSTS 헤더 무결성 절대 보존 정책
- `infra/docs/CERT-RENEWAL.md` — cert 자동 갱신과 nginx 재시작 hook
- `infra/docs/PHASE7-PREPARATION.md` — Phase 7에서 Traefik으로 이관 시 middleware로 rate-limit 재구현 예정
