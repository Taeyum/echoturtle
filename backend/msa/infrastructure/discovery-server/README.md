# discovery-server

Spring Cloud Netflix Eureka 기반 서비스 디스커버리 서버.

## 목적

로컬 개발 환경에서 MSA 서비스 인스턴스의 등록·조회를 담당한다.  
운영(k3s) 환경에서는 K3s 내장 DNS가 서비스 디스커버리를 대체하므로  
**이 모듈은 `local` profile 전용**이다.

## 포트

| 용도 | 포트 |
|------|------|
| Eureka 대시보드 / 클라이언트 등록 | 8761 |
| Actuator | 8761 |

## 기동 방법

```bash
# msa/ 루트에서 실행 — local profile 명시 필수
./gradlew :infrastructure:discovery-server:bootRun --args='--spring.profiles.active=local'
```

기동 후 브라우저에서 `http://localhost:8761` 접속하면 Eureka 대시보드를 확인할 수 있다.

> **Profile 미지정 시 fail-fast**: `--spring.profiles.active=local` 또는
> 환경변수 `SPRING_PROFILES_ACTIVE=local` 없이 기동하면 `IllegalStateException` 으로
> 즉시 종료된다. 운영 환경에 이 모듈을 배포하지 않도록 CI/CD 파이프라인에서 차단한다.

## Actuator 검증 체크리스트

기동 완료 후 아래 항목을 순서대로 확인한다.

- [ ] `http://localhost:8761` — Eureka 대시보드 정상 렌더링
- [ ] `curl http://localhost:8761/actuator/health` — HTTP 200, `{"status":"UP"}` 반환
- [ ] `curl http://localhost:8761/actuator/info` — HTTP 200 반환
- [ ] `curl http://localhost:8761/actuator/prometheus` — HTTP 200, Prometheus 메트릭 텍스트 반환

### 빠른 검증 (curl)

```bash
curl -s http://localhost:8761/actuator/health | python3 -m json.tool
```

기대 응답:

```json
{
  "status": "UP"
}
```

## 설정 요약

| 속성 | 값 | 설명 |
|------|----|------|
| `eureka.client.register-with-eureka` | `false` | 자기 자신을 Eureka에 등록하지 않음 |
| `eureka.client.fetch-registry` | `false` | 레지스트리 목록을 주기적으로 가져오지 않음 |
| `eureka.server.wait-time-in-ms-when-sync-empty` | `0` | 동기화 대기 없이 즉시 시작 (로컬 개발 최적화) |
| `management.endpoints.web.exposure.include` | `health,info,prometheus` | 노출 Actuator 엔드포인트 |

Eureka 설정 전체는 `application-local.yml` 에 위치하며 `local` profile 활성화 시에만 로드된다.

## 운영 환경 핸드오프 메모

운영(k3s) 환경에서의 서비스 디스커버리는 Infra 담당 영역이다.  
k3s 내장 CoreDNS가 `<service>.<namespace>.svc.cluster.local` 형식으로  
서비스를 해석하므로 Eureka 없이 Spring Cloud LoadBalancer + Kubernetes 연동으로 전환한다.

전환 시 클라이언트 서비스의 의존성 변경 사항:

- `spring-cloud-starter-netflix-eureka-client` 제거
- `spring-cloud-starter-kubernetes-client-loadbalancer` 추가 (Infra 담당 처리)
