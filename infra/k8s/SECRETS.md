# k8s Secret 운영 정책

## 1. 원칙

- **`secret.yaml`은 git에 커밋하지 않는다.** `.gitignore`로 차단.
- 각 디렉토리에는 형식 가이드용 **`secret.yaml.example`** 만 두고, 실제 값은 placeholder.
- 실제 비밀번호는 **클러스터에 직접 `kubectl create secret`** 으로 등록.
- placeholder는 절대 그대로 클러스터에 등록하지 않는다 — 운영 시 강력한 비번으로 교체 (`openssl rand -base64 24` 등).

## 2. 신규 환경 세팅 절차

새 클러스터(스테이징/운영)에 인프라를 깔 때 순서:

1. 레포 clone
2. 각 서비스 secret을 클러스터에 등록 (아래 §3 명령어)
3. `kubectl apply -f infra/k8s/<service>/` (secret.yaml은 없으니 자동 제외)

## 3. Secret 등록 명령어

> ⚠️ 비밀번호 평문 노출 방지를 위해 명령 앞에 **공백 한 칸** 두면 bash history에 안 남음 (`HISTCONTROL=ignorespace` 전제). 또는 환경변수에 담은 후 `unset`.

### 데이터 계층 (data namespace)

```bash
# postgresql
kubectl create secret generic postgresql-secret \
  --from-literal=POSTGRES_PASSWORD='<강력한_비번>' \
  -n data

```

### 캐시 계층 (cache namespace)

```bash
# mongodb
kubectl create secret generic mongodb-secret \
  --from-literal=MONGO_INITDB_ROOT_USERNAME='admin' \
  --from-literal=MONGO_INITDB_ROOT_PASSWORD='<강력한_비번>' \
  -n cache

# redis (필요 시)
kubectl create secret generic redis-secret \
  --from-literal=REDIS_PASSWORD='<강력한_비번>' \
  -n cache
```

### 앱 서비스 (app namespace)

각 서비스 디렉토리의 `secret.yaml.example`에서 필요한 키 확인 후 등록:

```bash
# 예시: auth-service
kubectl create secret generic auth-secret \
  --from-literal=<key1>='<value>' \
  --from-literal=<key2>='<value>' \
  -n app
```

대상 서비스 목록:
- auth-service / user-service / engagement-service / chat-media-service
- robot-device-service / robot-collection-service / vision-report-service

> 앱 서비스의 정확한 키 목록은 backend 코드 진입 후 각 서비스의 `application.yml` 참조해 확정. 현 시점에는 `secret.yaml.example`의 placeholder가 임시 키 이름.

## 4. Secret 확인

```bash
# 등록 여부 확인 (값은 안 봄)
kubectl get secret -n <namespace>

# 키 이름 + 바이트 수 확인
kubectl describe secret <name> -n <namespace>

# 실제 값 확인 (필요 시만, 평문 노출 주의)
kubectl get secret <name> -n <namespace> \
  -o jsonpath='{.data.<KEY>}' | base64 -d ; echo
```

## 5. Secret 회전 (rotation)

```bash
# 1. 새 secret 생성 (이름은 동일)
kubectl delete secret <name> -n <namespace>
kubectl create secret generic <name> \
  --from-literal=<KEY>='<새_비번>' \
  -n <namespace>

# 2. 해당 secret을 mount/env로 쓰는 pod 재시작
kubectl rollout restart statefulset/<name> -n <namespace>
# 또는
kubectl rollout restart deployment/<name> -n <namespace>
```

## 6. 평문 노출 사고 시

만약 진짜 비밀번호가 git에 commit되면:

1. **즉시 비밀번호 교체** (위 §5 회전 절차)
2. git history에서 제거하려면 BFG Repo-Cleaner 또는 `git filter-branch` 검토 — 단 공유 history 재작성이라 팀 영향 큼
3. 노출된 시점부터 교체 시점까지 비번이 유효했음을 인지하고 액세스 로그 점검

## 7. 향후 개선 후보 (현재 미적용)

| 옵션 | 설명 | 도입 시점 |
|---|---|---|
| **SealedSecrets** | 비번을 공개키로 암호화해 git에 commit, 클러스터 controller만 복호화 | 매니페스트 재현성 필요 시 |
| **External Secrets Operator + AWS Secrets Manager** | 외부 secret store에서 자동 동기화 | 운영 환경 진입 시 |
| **Vault** | HashiCorp Vault 연동, 동적 secret 발급 | 보안 요구사항 강화 시 |

현 6주 프로젝트 범위에서는 §1~5의 **gitignore + .example + 직접 등록** 패턴으로 충분. 위 솔루션은 운영 진입 후 별도 이슈로 검토.
