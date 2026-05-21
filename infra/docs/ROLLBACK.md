# EchoTurtle 인프라 롤백 시나리오

> 작성: 2026-05-11 (#272, Phase 6 진입 전 안전망)
> 관련 자료: `pre-msa-monolithic-20260511` git tag, `final_infra/sg-vxlan-rules.md`

장애 유형·범위에 따른 **4단계 롤백 시나리오**. 위로 갈수록 빠르고 좁은 범위, 아래로 갈수록 광범위·고비용.

---

## 현재 인프라 운영 구조 (2026-05-11 기준)

```
[사용자]
   ↓ HTTPS :443 (호스트 certbot 발급 인증서)
[Node-A 호스트]
   ├── Docker `echoturtle-nginx` (단독 `docker run`, nginx:alpine)
   │     TLS 종단 + 프록시
   │     마운트: /home/ubuntu/frontend/dist, /etc/letsencrypt, /home/ubuntu/nginx/default.conf
   │     ↓ proxy :8080
   │
   ├── Docker compose stack (`backend/monolithic-app/docker-compose.prod.yml`)
   │   네트워크: echoturtle-prod-net (bridge)
   │     ├── echoturtle-app-prod      (Spring monolithic, image: echoturtle-monolithic:prod, :8080)
   │     ├── echoturtle-postgres-prod (postgres:16-alpine, expose 5432, volume: echoturtle-postgres-data)
   │     ├── echoturtle-redis-prod    (redis:7-alpine, expose 6379, volume: echoturtle-redis-data)
   │     └── echoturtle-mongo-prod    (mongo:7, expose 27017, volume: echoturtle-mongo-data)
   │   환경변수: backend/monolithic-app/.env-prod (DB 비번, JWT, 기타 secret)
   │
   └── k3s 클러스터
        ├── Traefik (NodePort 30080/30443) — 대기 상태
        ├── ArgoCD, EMQX, monitoring stack, kafka-exporter
        ├── 데이터 계층 (별도 k8s 운영, 모놀리식과 별개)
        │     Node-B: postgres + kafka + debezium
        │     Node-C: redis + mongo
        └── BE/FE Deployments (replicas: 0, Phase 7 MSA 진입 시 활성화)
```

**핵심**:
- 외부 트래픽: **Docker nginx → Docker compose stack(app + DB)**. k8s와 별개로 운영
- k8s는 데이터·모니터링·MSA 대기 인프라 용
- Phase 7 MSA 전환 시 트래픽을 Traefik → k8s 서비스로 옮길 예정

---

## Level 1 — 서비스 단위 롤백 (목표 30초)

### 상황
특정 k8s 서비스 배포 후 장애 (CrashLoop, 응답 오류, OOM 등). 다른 서비스는 정상.

### 실행
```bash
# 직전 ReplicaSet으로 복구
kubectl rollout undo deployment/<서비스명> -n <namespace>

# 진행 상황 모니터링
kubectl rollout status deployment/<서비스명> -n <namespace>

# 특정 revision으로 복귀하려면 (history 조회 후)
kubectl rollout history deployment/<서비스명> -n <namespace>
kubectl rollout undo deployment/<서비스명> -n <namespace> --to-revision=<번호>
```

### 판단 기준
- Pod CrashLoopBackOff, OOMKilled 알림 발생
- 단일 서비스 영역 오류 로그
- 다른 의존 서비스는 정상 동작

### 실행자 / 시간
인프라 담당 / 30초~1분 (Pod 재시작 포함)

### 주의
- HPA 활성 deployment는 ReplicaSet revision 자주 바뀜 → `history`로 정확한 revision 확인
- StatefulSet은 ordered rollout이라 시간 더 걸림

---

## Level 2 — 매니페스트 롤백 (목표 3분)

### 상황
매니페스트(values.yaml / Deployment 등) 변경 push 후 여러 서비스 장애.
ArgoCD가 잘못된 manifest로 sync한 직후.

### 실행
```bash
# 잘못된 commit 식별
git log --oneline -10 -- infra/k8s/

# 해당 commit revert (새 commit 생성 — 안전)
git checkout dev
git revert <문제_commit>
git push origin dev

# dev → release MR (squash 충돌 시 -X ours 패턴)
# 머지 후 ArgoCD가 ~3분 내 자동 sync
```

### 판단 기준
- ArgoCD UI에서 여러 Application이 동시에 OutOfSync/Degraded
- 최근 dev→release 머지 직후 발생
- 단일 서비스 문제가 아닌 광범위 영향

### 실행자 / 시간
인프라 담당 / 3~5분 (commit + push + ArgoCD sync 대기 포함)

### 주의
- `git revert`는 새 commit 생성 (history 보존). **`git reset --hard` 금지** (원격 push 충돌 + 다른 작업자 영향)
- ArgoCD selfHeal 활성 상태라 git만 되돌리면 자동 적용
- prune이 켜져있어서 revert에 의해 누락된 리소스는 자동 삭제 — 신중

---

## Level 3 — 전체 릴리즈 롤백 (목표 5분)

### 상황
release 브랜치 전체에 문제 (다수 매니페스트 + 코드 동시 회귀).
ArgoCD UI에서 전체 Application의 다수가 Degraded.

### 실행 옵션 A — ArgoCD UI History 롤백 (안전, 권장)
```
1. ArgoCD UI (https://localhost:9090, SSH 터널 + port-forward — 메모리 박힌 9090 패턴)
2. 각 Application 클릭 → "HISTORY AND ROLLBACK"
3. 이전 정상 revision 선택 → Rollback
4. 모든 Application 반복
```

### 실행 옵션 B — git tag 기반 release 강제 복구 (위험)
```bash
# 직전 안정 태그 또는 v0.5.7 같은 알려진 버전
git checkout release
git pull
git reset --hard pre-msa-monolithic-20260511   # 또는 v0.5.7
git push origin release --force-with-lease

# ArgoCD 자동 sync (~3분)
```

### 판단 기준
- Level 2 revert로도 해결 안 됨
- 다수 서비스 동시 장애
- 직전 정상 상태 명확히 알 수 있음 (tag 존재)

### 실행자 / 시간
인프라 담당 / 5~10분

### 주의
- **force push 매우 위험** — `--force-with-lease`로 다른 사람 push 덮어쓰기 방지
- 옵션 B 실행 전 팀 공유 (BE/FE 작업 손실 가능성)
- 옵션 A가 더 안전 (history 보존)

---

## Level 4 — MSA → 모놀리식 비상 복구 (목표 10분)

### 상황
**Phase 7 MSA 전환 후** 전체 MSA 장애. ArgoCD/매니페스트 롤백으로 안 풀림.
사용자 트래픽 즉시 복구 최우선.

### 전제 조건 (Phase 7 진입 시점에 반드시 보장)
- ✅ `pre-msa-monolithic-20260511` git tag 존재
- ✅ Docker compose stack 4 컨테이너 **`docker rm` 안 됨** (stop만)
  - `echoturtle-app-prod`, `echoturtle-postgres-prod`, `echoturtle-redis-prod`, `echoturtle-mongo-prod`
- ✅ Docker `echoturtle-nginx` 컨테이너 stop 후 보존 (rm 안 됨)
- ✅ Docker 이미지 보존 (`docker image ls`에서 확인):
  - `nginx:alpine`, `postgres:16-alpine`, `redis:7-alpine`, `mongo:7`, `echoturtle-monolithic:prod`
- ✅ Docker 볼륨 보존 (`docker volume ls`에서 확인 — **데이터 손실 방지의 핵심**):
  - `echoturtle-postgres-data`, `echoturtle-redis-data`, `echoturtle-mongo-data`
- ✅ 호스트 파일 보존:
  - `/home/ubuntu/nginx/default.conf` (nginx 설정)
  - `/home/ubuntu/frontend/dist/` (FE 빌드)
  - `/etc/letsencrypt/` (TLS 인증서)
  - `/home/ubuntu/S14P31C205/backend/monolithic-app/.env-prod` (DB 비번 등)
  - `/home/ubuntu/S14P31C205/backend/monolithic-app/docker-compose.prod.yml`

### 실행 (Node-A SSH)
```bash
# 1. Traefik이 80/443 점유하고 있으면 해제
#    Phase 7에서 Traefik Service type을 변경해놨을 가능성 →
#    NodePort(30080/30443)로 복원하거나 hostPort 제거
kubectl -n kube-system patch svc traefik --type=merge -p '{
  "spec":{
    "type":"NodePort",
    "ports":[
      {"port":80,"nodePort":30080,"targetPort":80,"protocol":"TCP","name":"web"},
      {"port":443,"nodePort":30443,"targetPort":443,"protocol":"TCP","name":"websecure"}
    ]
  }
}'

# (또는 Traefik Deployment의 hostPort 80/443 제거 — 매니페스트 따라)

# 2. 포트 해제 확인 (수 초 대기)
sudo ss -tlnp 'sport = :80 or sport = :443'   # 비어있어야 함

# 3. compose stack 재가동 (postgres → mongo → redis → app 순서로 depends_on 자동 해결)
cd ~/S14P31C205/backend/monolithic-app
docker compose -f docker-compose.prod.yml --env-file .env-prod up -d

# stack health 확인 (app은 start_period 90s)
docker compose -f docker-compose.prod.yml ps
docker compose -f docker-compose.prod.yml logs -f app | head -50

# 4. nginx 재가동 (TLS 종단 + 8080 프록시)
docker start echoturtle-nginx

# 5. 포트 점유 + 외부 응답 확인
sudo ss -tlnp 'sport = :80 or sport = :443'   # docker-proxy 다시 보여야 함
curl -kI https://echoturtle.kr | head -3       # 200/301 응답
```

### 컨테이너가 사라졌을 경우 (최악 시나리오 — 5분 추가)
컨테이너만 `docker rm`됐고 **이미지·볼륨은 보존**된 경우, compose가 알아서 재생성:
```bash
cd ~/S14P31C205/backend/monolithic-app
docker compose -f docker-compose.prod.yml --env-file .env-prod up -d --force-recreate
```
nginx 컨테이너는 단독이라 수동 재생성:
```bash
docker run -d --name echoturtle-nginx --restart always \
  -p 80:80 -p 443:443 \
  -v /home/ubuntu/frontend/dist:/usr/share/nginx/html \
  -v /etc/letsencrypt:/etc/letsencrypt \
  -v /home/ubuntu/nginx/default.conf:/etc/nginx/conf.d/default.conf \
  nginx:alpine
```

### 볼륨까지 손실된 경우 — 데이터 복구 시나리오
**원칙: 볼륨 절대 삭제 금지**. 만약 발생 시:
- postgres: `final_infra/`에 정기 pg_dump 백업 있다면 복원 (현재 정책 없음 → Phase 6 검토)
- redis: 캐시라 데이터 손실 허용 (AOF 보존되긴 함)
- mongo: 백업 있어야 함 (현재 정책 없음 → Phase 6 검토)

### 판단 기준
- Phase 7 진입 후 MSA 전체 장애
- Level 1~3 시도해도 5분 내 복구 안 됨
- 사용자 트래픽 즉시 복구 필요
- 시연/심사 직전 같은 critical 상황

### 실행자 / 시간
인프라 담당 / 7~10분 (정상 시), 12~15분 (컨테이너 재생성 시)

### 주의 — 절대 금지 항목 (Phase 7 MSA 전환 시 반드시 보존)
- ❌ `docker rm <컨테이너>` — stop만, rm은 금지
- ❌ `docker volume rm echoturtle-*-data` — 데이터 영구 손실
- ❌ `docker system prune -a` — 이미지·볼륨 일괄 삭제 위험
- ❌ `/etc/letsencrypt/` 디렉토리 삭제 — TLS 인증서 휘발
- ❌ `.env-prod` 삭제 — DB 비번 손실, 컨테이너 재생성 불가
- ❌ docker-compose.prod.yml 수정 (compose 파일 자체) — 백업본 있어도 cluster state 깨질 수 있음

---

## Phase 6 cert-manager 도입 시 주의 (관련 노트)

현재 외부 트래픽의 TLS는 **호스트 certbot이 `/etc/letsencrypt`에 발급**, Docker nginx가 마운트해서 사용 중.

Phase 6에서 cert-manager(k8s)를 도입할 때:
- **메인 도메인 `echoturtle.kr` 인증서는 그대로 호스트 certbot 유지** (Docker nginx가 쓰는 것)
- cert-manager는 **별도 도메인만** 발급: `argocd.echoturtle.kr`, `grafana.echoturtle.kr`, (선택) `mqtt.echoturtle.kr`
- 둘이 충돌 안 나도록 도메인 분리 유지
- Phase 7 MSA 전환 시 호스트 certbot 인증서 → cert-manager로 이관 가능성 검토 (별도 작업)

---

## 사전 안전망 (Phase 6 진입 전 완료해야 할 작업)

- [x] git tag `pre-msa-monolithic-20260511` on release 브랜치
- [x] `~/nginx/default.conf` 백업 → `~/nginx/default.conf.pre-msa-20260511`
- [x] `.env-prod` 백업 → `final_infra/.env-prod.pre-msa-20260511` (레포 외부, secret 디렉토리)
- [x] `~/nginx/freeze-record.txt` 작성 (이미지 ID, 포트, 마운트, 볼륨 목록)
- [x] 본 문서 작성 (`infra/docs/ROLLBACK.md`)
- [ ] (Phase 6 진행 중) DB 백업 정책 추가 — pg_dump / mongodump 스케줄링

---

## 발표·시연 시 강조 포인트

- **Level 1**: "k8s rollout으로 단일 서비스 30초 안에 직전 버전으로 복구"
- **Level 2**: "GitOps의 강점 — git revert만으로 안전 롤백, ArgoCD가 자동 적용"
- **Level 3**: "ArgoCD History 또는 git tag로 release 전체 시점 복귀"
- **Level 4**: "MSA에 치명적 장애 발생해도 10분 내 모놀리식 비상 복구 — 사전 프리징(`docker stop` 보존 + 볼륨/이미지/.env-prod 보존) 정책 덕분에 데이터 손실 0" — 컨설턴트 임팩트 핵심
