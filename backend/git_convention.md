# 🐢 Git Convention — Backend

> Git Flow 기반 + GitLab MR 워크플로우. pre-commit hook으로 자동 검증.

---

## 1. 브랜치 구조

```
main ← 배포 완료된 안정 버전
 └── release/* ← 배포 준비 (QA, 핫픽스)
      └── dev ← 통합 개발 브랜치 (본 저장소 default)
           ├── {이슈번호}-feat-{slug}     ← 기능 개발
           ├── {이슈번호}-fix-{slug}      ← 버그 수정
           ├── {이슈번호}-refactor-{slug} ← 리팩토링
           ├── {이슈번호}-chore-{slug}    ← 빌드/설정/인프라
           ├── {이슈번호}-docs-{slug}     ← 문서
           └── {이슈번호}-hotfix-{slug}   ← 긴급 수정 (main에서 분기)
```

| 브랜치 | 용도 | 보호 | 머지 대상 |
|---|---|---|---|
| `main` | 배포된 안정 코드 | Protected | ← release |
| `release/*` | 배포 전 QA·안정화 | Protected | ← dev, → main |
| `dev` | 통합 개발 | Protected (MR only) | ← 이슈 브랜치 |
| `{이슈번호}-feat-{slug}` | 기능 개발 | — | → dev |
| `{이슈번호}-fix-{slug}` | 버그 수정 | — | → dev |
| `{이슈번호}-refactor-{slug}` | 리팩토링 | — | → dev |
| `{이슈번호}-chore-{slug}` | 빌드/설정 | — | → dev |
| `{이슈번호}-docs-{slug}` | 문서 | — | → dev |
| `{이슈번호}-hotfix-{slug}` | 긴급 배포 수정 | — | → main & dev |

---

## 2. 파트 prefix (이슈/MR 타이틀용)

| 파트 | prefix | 예시 |
|---|---|---|
| Frontend | `[FE]` | `[FE] feat: 홈 대시보드 UI 구현` |
| Backend | `[BE]` | `[BE] feat: 쓰레기 데이터 API 설계` |
| Embedded | `[EM]` | `[EM] feat: 흡입 모듈 모터 제어` |
| AI/ML | `[AI]` | `[AI] feat: 쓰레기 인식 모델 학습` |
| Infra | `[INFRA]` | `[INFRA] chore: CI/CD 파이프라인 구축` |
| 공통/기타 | `[ALL]` | `[ALL] docs: README 업데이트` |

---

## 3. 이슈 / MR 타이틀 컨벤션

### 형식
```
[파트] type: 제목
```

### 예시
```
[BE] feat: 인증 인프라 (JWT/OAuth/Refresh/Guest)
[BE] chore: 프로젝트 초기 세팅 (빌드/Docker/Flyway/Security 뼈대)
[FE] feat: qr 인터랙션 페이지 구현
[BE] fix: 토큰 만료 처리 버그
[INFRA] refactor: docker compose 구조 개선
[ALL] docs: README 업데이트
```

### 규칙
- 소문자로 시작 (type 부분)
- 제목 끝에 마침표 금지
- 한글 기준 25자 이내 권장 (영문 기준 50자)

---

## 4. 브랜치 네이밍 컨벤션

### 형식
```
{이슈번호}-{type}-{간단설명}
```
- 하이픈(`-`) 구분 (kebab-case)
- 이슈번호 앞에 오면 GitLab 이슈 ↔ 브랜치 자동 연결

### 브랜치 type (6종)

| type | 용도 |
|---|---|
| `feat` | 새 기능 |
| `fix` | 버그 수정 |
| `refactor` | 리팩토링 (기능 변화 없음) |
| `chore` | 빌드·설정·인프라 설정 등 기타 |
| `docs` | 문서 |
| `hotfix` | 긴급 수정 (main에서 분기) |

### 예시
```
5-chore-project-setup
42-feat-trash-detection-model
58-fix-motor-calibration
71-refactor-api-response-structure
99-hotfix-sensor-timeout
```

> pre-commit `check_branch_naming.py` 훅이 위 패턴을 강제. 위반 시 commit 실패.

---

## 5. 커밋 메시지 컨벤션

### 형식 (Conventional Commits + scope)
```
<type>(<scope>): <subject>

<body> (선택)
```

### 규칙
- 한 커밋에는 **한 가지 문제만** 담기
- subject는 소문자, 끝에 `.` 금지
- subject는 한글 25자 / 영문 50자 이내
- body는 선택. 필요하면 작성

### 예시
```
feat(be): 인증 인프라 JWT RS256 키/Issuer/Validator 추가
fix(be): 토큰 만료 처리 엣지 케이스 처리
refactor(be): 모터 드라이버 코드 구조 개선
chore(config): .gitignore 보안 패턴 추가
docs(docs): 트랜잭션 관리 가이드 추가
test(be): 인증 통합 테스트 추가
```

### Type (12종 — 핵심 11 + init)

| type | 설명 |
|---|---|
| `feat` | 새로운 기능 추가 |
| `fix` | 버그 수정 |
| `refactor` | 리팩토링 (기능 변화 없음) |
| `chore` | 빌드/패키지/설정 기타 |
| `docs` | 문서 |
| `style` | 포맷·세미콜론 등 (코드 동작 무변경) |
| `test` | 테스트 추가/수정 |
| `perf` | 성능 개선 |
| `build` | 빌드 시스템 변경 |
| `ci` | CI/CD 설정 |
| `revert` | 커밋 되돌리기 |
| `init` | 프로젝트 초기 파일 생성 |

### Scope (11종 — 약어)
`fe`, `be`, `em`, `ai`, `infra`, `all`, `common`, `config`, `docs`, `test`, `deps`

**파트 prefix ↔ scope 매핑**:

| 이슈/MR prefix | 커밋 scope |
|---|---|
| `[FE]` | `fe` |
| `[BE]` | `be` |
| `[EM]` | `em` |
| `[AI]` | `ai` |
| `[INFRA]` | `infra` |
| `[ALL]` | `all` |

**함수별 scope** (파트 공통): `common` (공유 유틸), `config` (설정 파일), `docs` (문서), `test` (테스트 전용), `deps` (의존성)

> Backend 단일 레포에서는 기본적으로 `be` 사용. 설정 파일 수정 시 `config`, 의존성 업데이트 시 `deps`.

---

## 6. MR 타이틀 = 이슈 타이틀

이슈 타이틀을 그대로 복사하여 MR 타이틀로 사용한다. Squash Merge 설정 시 커밋 메시지가 이슈 타이틀이 되어 `dev` 브랜치 히스토리가 깔끔하게 유지된다.

```
이슈: [BE] feat: 인증 인프라 (JWT/OAuth/Refresh/Guest)
  └── MR 타이틀: [BE] feat: 인증 인프라 (JWT/OAuth/Refresh/Guest)
       └── Squash 커밋: [BE] feat: 인증 인프라 (JWT/OAuth/Refresh/Guest)
```

**Squash Merge 필수 설정** — MR 생성 시 "Squash commits when merge" 체크박스 ON.

---

## 7. 전체 워크플로우

```
① 이슈 생성 (/gl-issue, 템플릿 사용)
    ↓
② 이슈에서 브랜치 생성 (/gl-branch <이슈번호>)
    ↓
③ 로컬 작업 + 커밋 (커밋 컨벤션 준수)
    ↓
④ push (git push -u origin <브랜치>)
    ↓
⑤ MR 생성 (/gl-mr, 타이틀 = 이슈 타이틀)
    ↓
⑥ 코드 리뷰 + Approve
    ↓
⑦ Squash Merge → dev
    ↓
⑧ 이슈 자동 Close (MR 본문의 Closes #N)
```

---

## 8. 이슈 / MR 템플릿

로컬 관리: `.claude/knowledge/gitlab/templates/` — `/gl-issue`, `/gl-mr` 스킬이 호출 시 Read하여 description에 주입.

### 이슈 템플릿

| 파일 | 용도 |
|---|---|
| `issue-feat.md` | 새 기능 개발 |
| `issue-fix.md` | 버그 수정 |
| `issue-refactor.md` | 리팩토링 |
| `issue-chore.md` | 빌드/설정/인프라 |
| `issue-docs.md` | 문서 |

### MR 템플릿

| 파일 | 용도 |
|---|---|
| `mr-default.md` | 일반 MR (dev 머지) |
| `mr-release.md` | 릴리즈 MR (main 머지) |
| `mr-hotfix.md` | 핫픽스 MR (main 직접 머지) |

---

## 9. Release / Hotfix 플로우

### Release
```
① dev에서 release/v1.0.0 브랜치 분기
② QA 진행 → 버그는 release 브랜치에서 직접 수정
③ QA 완료 → main으로 Merge + 태그 (v1.0.0)
④ main → dev로 역머지
⑤ release 브랜치 삭제
```

### Hotfix
```
① main에서 {이슈번호}-hotfix-{slug} 브랜치 분기
② 긴급 수정 → MR → main 머지 + 태그 (v1.0.1)
③ main → dev로 역머지
④ hotfix 브랜치 삭제
```

---

## 10. pre-commit 설정 및 설치

### 필수 파일 (backend/ 루트)
```
.pre-commit-config.yaml
pyproject.toml
scripts/check_branch_naming.py
```

### 설치 (Windows)
```bash
py -m pip install --upgrade pip
py -m pip install pre-commit commitizen

py -m pre_commit install
py -m pre_commit install --hook-type commit-msg
```

### 설치 (macOS / Linux)
```bash
pip3 install pre-commit commitizen

pre-commit install
pre-commit install --hook-type commit-msg
```

### 동작 확인
```bash
# 전체 훅 실행
pre-commit run --all-files

# commit-msg 훅 테스트
echo "feat(backend): add login endpoint" > .git/COMMIT_EDITMSG
pre-commit run --hook-stage commit-msg commitizen --commit-msg-filename .git/COMMIT_EDITMSG
```

검증 항목:
1. 브랜치 이름이 `{이슈번호}-{type}-{slug}` 패턴인지
2. 커밋 메시지가 `<type>(<scope>): <subject>` 형식인지

---

## 11. 라벨 체계

현재 프로젝트 라벨 (GitLab): `AI`, `BE`, `EM`, `FE`, `Infra`

이슈 생성 시 `/gl-issue` 스킬이 `glab label list`로 실시간 조회하여 사용자에게 선택지로 제시. 필요 시 추가 라벨(`bug`, `enhancement`, `urgent` 등)을 GitLab 설정에서 신규 생성 후 사용.
