# CI/CD 정책 (Phase 4)

## 0. 흐름 개요

GitLab CI + ArgoCD App-of-Apps + ArgoCD Image Updater 기반 GitOps 파이프라인.

```
개발자 push to dev → CI build/test (품질 게이트)
                  ↓ MR + Squash Merge
dev → release 머지 → CI 이미지 빌드 + ECR push (CI는 여기까지)
                  ↓
[ArgoCD Image Updater]  ECR polling (1~5분 주기)
                  ↓ 새 이미지 발견
            매니페스트 image tag 자동 patch
            (release 브랜치에 ArgoCD가 직접 commit)
                  ↓
[ArgoCD App-of-Apps]  release 브랜치 변경 감지
                  ↓ 자동 sync
              k3s 클러스터 자동 배포
```

**핵심 변경 (#135 도입)**: CI는 ECR push까지만 책임. release 브랜치에 매니페스트 push는 ArgoCD Image Updater가 담당. 이전 deploy job(sed + git push)은 제거.

## 1. ✅ 확정값 (v21 adopted SSoT 추종)

### 서비스 분리 단위 (10개)

| # | 서비스 | 종류 | 포트 | healthcheck |
|---|---|---|---|---|
| 1 | `auth-service` | Spring Boot | 8080 | `/actuator/health` |
| 2 | `user-service` | Spring Boot | 8080 | `/actuator/health` |
| 3 | `engagement-service` | Spring Boot | 8080 | `/actuator/health` |
| 4 | `chat-media-service` | Spring Boot | 8080 | `/actuator/health` |
| 5 | `robot-device-service` | Spring Boot | 8080 | `/actuator/health` |
| 6 | `robot-collection-service` | Spring Boot | 8080 | `/actuator/health` |
| 7 | `vision-report-service` | Spring Boot (Java orchestrator) | 8080 | `/actuator/health` |
| 8 | `api-gateway` | Spring Cloud Gateway | 8080 | `/actuator/health` |
| 9 | `mqtt-bridge` | Spring Boot + HiveMQ Client | 8080 | `/actuator/health` |
| 10 | `vision-model-service` | Python FastAPI / ONNX | (gRPC) | `grpc_health_v1` |

### Vision Report 특수 구조

300-vision-report-service-v9 §11.1:

> Vision Report Java Orchestrator + Python vision-model-service 2-process 운영. Dockerfile 2개 (Spring Boot, Python) → 별도 ECR repo + 별도 Deployment

- 1 디렉토리(잠정) / 2 이미지 / 2 Deployment
- Spring orchestrator: `turtle-vision-report-service`
- Python 모델 서버: `turtle-vision-model-service`

### 이미지 컨벤션

- ECR registry: `600696219486.dkr.ecr.ap-northeast-2.amazonaws.com`
- repo prefix: `turtle-` (v21 adopted SSoT 전체에서 일관 사용 — `turtle-photos`, `turtle-robot-images`, `turtle-ai-reports` 등)
- 이미지 이름: `turtle-<service>` (예: `turtle-auth-service`)
- 태그: `$CI_COMMIT_SHORT_SHA` (잠정. SemVer / latest 추가는 별도 결정)

## 2. ⏳ 잠정값 — INFRA-BE 협의 필요

매니페스트엔 잠정값으로 박혀있음. 어긋날 시 sed 일괄 정정으로 대응 가능 (비용 작음).

| 항목 | 잠정값 | 어긋날 시 정정 비용 |
|---|---|---|
| 모노레포 디렉토리 | `backend/<service>/` (kebab-case) | sed로 path 교체 — 5분 |
| Gradle 빌드 명령 | standalone: `cd backend/<svc> && gradle build -x test` | 또는 root multi-module `gradle :<svc>:build` — 명령만 변경 |
| Dockerfile 위치 | `backend/<service>/Dockerfile` | `docker build -f` flag 추가 |
| Spring profile 활성화 | 미정 (잠정: `SPRING_PROFILES_ACTIVE` env) | application.yml 변경 |
| 통합 secret 매트릭스 | adopted §9 Storage Matrix 참조 | Phase 5에서 ConfigMap·Secret 작성 시 통합 |
| 이미지 태그 전략 | SHA만 (잠정) | latest / SemVer / branch tag 추가 가능 |
| MSA 분리 시점 | 미정 | BE sprint 일정에 따라 결정 |

## 3. ⏸ Placeholder (현재 `when: never`)

머지 직후엔 동작 X. 활성화는 한 줄 변경(`when: never` 제거).

| 영역 | 활성화 조건 |
|---|---|
| **vision-model (Python)** | BE가 디렉토리·Dockerfile 확정 → 매니페스트의 `when: never` 제거 + 빌드/Dockerfile 위치 박기 |
| **frontend** | FE 팀이 nginx multistage Dockerfile 작성 → 매니페스트 활성화 + npm build job 추가 |

## 4. ⛔ CI 대상에서 제외

| 영역 | 제외 사유 |
|---|---|
| `ai/` | 모델 학습/추론 코드. ECR image build 대상 아님. 모델 artifact 검증은 별도 정책 |
| `edge/` | Jetson 임베디드 펌웨어. 클라우드 ECR push 의미 X. Jetson 디바이스에 직접 build/deploy |
| `infra/` | ArgoCD 전담. CI 무한루프 방지를 위해 changes 필터에서 제외 |

## 5. GitLab CI/CD Variables (UI 직접 등록 필요)

매니페스트엔 절대 평문 X. **GitLab project Settings > CI/CD > Variables** UI에서 직접 등록:

| 키 | 값 | 옵션 |
|---|---|---|
| `AWS_ACCESS_KEY_ID` | (IAM Access Key) | Masked, Protected |
| `AWS_SECRET_ACCESS_KEY` | (IAM Secret Key) | Masked, Protected |
| `AWS_DEFAULT_REGION` | `ap-northeast-2` | Visible |

`Protected: true`이면 protected branch(release / main)에서만 노출됨.

## 6. 트리거 조건 (workflow rules)

| 이벤트 | 트리거 | 비고 |
|---|---|---|
| MR 이벤트 (`merge_request_event`) | ❌ never | 트러블슈팅 #12·#13 회피 (이슈 #6 MR 파이프라인 반복 실패 원인) |
| dev push + `backend/<svc>/**` 변경 | ✅ build + test | 해당 서비스만 |
| dev push + `frontend/**`, `ai/**`, `edge/**` 변경 | ⏸ 현재 placeholder | 활성화 시 build job |
| release push + `backend/<svc>/**` 변경 | ✅ docker build + ECR push (deploy job 제거됨, #135) | 해당 서비스만. 이후 ArgoCD Image Updater가 매니페스트 patch 담당 |
| release push + `infra/**` 변경 | ❌ never | ArgoCD App-of-Apps 전담 |
| 그 외 | ❌ never | |

## 7. ArgoCD App-of-Apps + Image Updater (#135)

### 구조

```
ArgoCD UI
  └─ echoturtle-root (부모, infra/k8s/infra/argocd/applications/ 감시)
       ├─ auth-service        (자식 → infra/k8s/node-a/auth-service/)
       ├─ user-service        (자식 → infra/k8s/node-a/user-service/)
       ├─ engagement-service
       ├─ chat-media-service
       ├─ robot-device-service
       ├─ robot-collection-service
       ├─ vision-report-service
       ├─ api-gateway
       ├─ mqtt-bridge
       ├─ vision-model-service
       └─ frontend            (→ infra/k8s/node-a/nginx-frontend/)
```

각 자식 Application은 다음 annotation 박힘:

```yaml
argocd-image-updater.argoproj.io/image-list: app=600696219486.dkr.ecr.ap-northeast-2.amazonaws.com/turtle-<service>
argocd-image-updater.argoproj.io/app.update-strategy: latest
argocd-image-updater.argoproj.io/write-back-method: git
argocd-image-updater.argoproj.io/git-branch: release
```

### 동작 흐름

1. CI가 `turtle-<svc>:abc123` ECR에 push
2. ArgoCD Image Updater (1~5분 주기 polling)가 ECR에서 `latest` 태그(=가장 최신 SHA)를 발견
3. Image Updater가 release 브랜치의 해당 deployment.yaml `image:` 라인을 patch + commit
4. ArgoCD App-of-Apps가 release 변경 감지 → 자동 sync → k3s 배포

### baseline 정책 — `replicas: 0`

매니페스트에 `replicas: 0` 박혀있음. 이유:
- BE 코드 미진입이라 ECR에 진짜 이미지 없음
- 매니페스트 image는 `image: nginx` placeholder (Image Updater가 덮어쓸 예정)
- replicas: 0이면 Deployment 객체만 생성 + pod 0개 → 자원 낭비 X
- BE 진입 후 첫 ECR push + Image Updater patch 완료 → 별도 PR로 `replicas: 1+` 활성화

### Image Updater ECR 인증

별도 IAM `argocd-image-updater-ecr-read` (AmazonEC2ContainerRegistryReadOnly) Access Key를
ArgoCD Secret으로 등록. CI의 `gitlab-ci-ecr-push`(PowerUser)와 권한 분리.

## 8. 후속 이슈

- ✅ **#134 — gitlab-ci 파이프라인 활성화** (머지 완료)
- 🔄 **#135 — ArgoCD App-of-Apps + Image Updater** (본 PR)
- (BE MSA 분리 후) — 잠정값 정정 + Python·frontend 활성화 + replicas 1+
- (BE 답변 후) — Spring profile 활성화 / 이미지 태그 전략 / MSA 분리 시점 통합 정책

## 9. 관련 트러블슈팅

`echoturtle-infra-planning` 스킬 §14 참조:

- **#12**: `.gitlab-ci.yml` script 멀티라인 YAML invalid → 한 줄로 합침 (#135에서 deploy job 제거하면서 함정 자체 사라짐)
- **#13**: workflow.rules `- when: never` 단독으로는 MR 파이프라인 막지 못 함 → `merge_request_event` 명시 제외 필요
- **#19**: ECR repo 명명 SSoT 일관성 (`turtle-` prefix)
- **#20**: deploy job sed 패턴 vs 매니페스트 placeholder 불일치 — 본 PR로 해결 (Image Updater가 sed 대체)
- **#21**: CI_JOB_TOKEN의 Protected Branch push 거부 — 본 PR로 해결 (CI는 release push 안 함)
