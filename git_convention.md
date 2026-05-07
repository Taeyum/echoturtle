## 1. 목적

커밋 시 아래 규칙을 자동 검사한다.

- 커밋 메시지 형식: Conventional Commits
- 브랜치 이름 형식: `{JiraKey}-{type}-{간단설명}` (GitLab/Jira 연동 기준)

---

## 2. 필수 파일 (루트 위치)

```
.pre-commit-config.yaml
pyproject.toml
scripts/check_branch_naming.py
git_convention.md
```

---

## 3. 설정 파일

### 3.1 .pre-commit-config.yaml

```
repos:
  - repo: https://github.com/commitizen-tools/commitizen
    rev: v3.13.0
    hooks:
      - id: commitizen
        stages: [commit-msg]

  - repo: local
    hooks:
      - id: check-branch-naming
        name: Check Branch Naming Strategy
        entry: python3 scripts/check_branch_naming.py
        language: system
        pass_filenames: false
        stages: [pre-commit]
```

---

### 3.2 pyproject.toml

```
[tool.commitizen]
name = "cz_customize"
version = "1.0.0"
tag_format = "$version"
filter_bypass = ["Merge branch", "Merge pull request", "WIP"]

[tool.commitizen.customize]
message_template = "{{change_type}}({{scope}}): {{message}}"

schema_pattern = "(?s)(feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert)(\\(\\S+\\))?!?:( [^\\n\\r]+)+((?:\\n(?:[ \\t]*\\n)*|\\n)+(?:[ \\t]*\\n)*[a-zA-Z\\s]+)*$"

scopes = [
  "fe",
  "be",
  "em",
  "ai",
  "infra"
]

types = [
  { value = "feat", name = "feat: 새로운 기능" },
  { value = "fix", name = "fix: 버그 수정" },
  { value = "build", name = "build: 빌드 관련 변경" },
  { value = "perf", name = "perf: 성능 개선" },
  { value = "refactor", name = "refactor: 리팩토링" },
  { value = "docs", name = "docs: 문서 수정" },
  { value = "test", name = "test: 테스트 코드" },
  { value = "ci", name = "ci: CI/CD 설정" },
  { value = "chore", name = "chore: 기타 작업" },
  { value = "revert", name = "revert: 커밋 되돌리기" },
  { value = "style", name = "style: 포맷 수정" }
]
```

---

## 4. 브랜치 네이밍 규칙

허용 패턴:

```
main
dev
release/<version>
<이슈번호>-<type>-<간단설명>
S14P31C205-<이슈번호>-<type>-<간단설명>
```

- `type` ∈ `feat`, `fix`, `refactor`, `hotfix`
- 간단설명은 kebab-case(소문자 + 숫자 + 하이픈)
- Jira 키 또는 이슈 번호가 앞에 오면 GitLab 이슈 ↔ 브랜치 자동 연결 + 번호순 정렬로 추적이 쉬움

예시:

```
main
dev
release/v1.0.0
42-feat-trash-detection-model
58-fix-motor-calibration
71-refactor-api-response-structure
99-hotfix-sensor-timeout
S14P31C205-680-feat-rtabmap-map-merge
```

---

## 5. 커밋 메시지 규칙

형식:

```
S14P31C205-<번호> <type>(<scope>): <subject>
```

scope 목록:

| scope | 영역 |
| --- | --- |
| `fe` | 프론트엔드 |
| `be` | 백엔드 |
| `em` | 임베디드 |
| `ai` | AI/ML |
| `infra` | 인프라 (CI/CD, Docker, 배포, 서버 설정) |

예시:

```
feat(fe): add dashboard page
feat(be): add login API
feat(ai): add prediction logic
feat(em): add device interface
S14P31C205-680 feat(em): add rtabmap map merge verification

fix(fe): resolve layout issue
fix(be): handle token expiration

chore(infra): add github actions
```

---

## 6. 설치

### Windows

```
py -m pip install --upgrade pip
py -m pip install pre-commit commitizen

py -m pre_commit install
py -m pre_commit install --hook-type commit-msg
```

### macOS / Linux

```
pip3 install pre-commit commitizen

pre-commit install
pre-commit install --hook-type commit-msg
```

---

## 7. 동작 확인

```
pre-commit run --all-files
echo "feat(be): add login endpoint" > .git/COMMIT_EDITMSG
pre-commit run --hook-stage commit-msg commitizen --commit-msg-filename .git/COMMIT_EDITMSG
```

검증:

1. 잘못된 브랜치 → 실패
2. 잘못된 커밋 메시지 → `commit-msg` 훅에서 실패
3. 규칙 준수 → 성공

---

## 8. 권장 워크플로우

```
# 이슈 번호를 포함한 브랜치로 체크아웃
git checkout -b 42-feat-login-api

git add .
git commit -m "feat(be): add login endpoint"

git push origin 42-feat-login-api
```

MR 생성 후 `dev` 또는 `main`에 merge.
