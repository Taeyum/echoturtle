## 1. 목적

커밋 시 아래 규칙을 자동 검사한다.

- 커밋 메시지 형식: Conventional Commits
- 브랜치 이름 형식: Gitflow 스타일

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
        entry: python scripts/check_branch_naming.py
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
  "frontend",
  "backend",
  "infra",
  "ai",
  "edge",
  "common",
  "config",
  "docs",
  "test",
  "deps"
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
feature/<name>
bugfix/<name>
hotfix/<name>
release/<name>
support/<name>

main
develop
```

예시:

```
feature/login-api
feature/dashboard-ui
bugfix/token-error
hotfix/auth-critical
release/v1.0.0
```

---

## 5. 커밋 메시지 규칙

형식:

```
<type>(<scope>): <subject>
```

예시:

```
feat(frontend): add dashboard page
feat(backend): add login API
feat(ai): add prediction logic
feat(edge): add device interface

fix(frontend): resolve layout issue
fix(backend): handle token expiration

chore(infra): add github actions
docs(docs): update README
test(backend): add integration test
chore(deps): update axios version
```

추가 기준:

- `scope`는 작업 영역(`frontend`, `backend`, `edge`) 또는 작업 성격(`deps`, `docs`, `test`) 중 하나만 사용한다.
- 의존성 업데이트는 기본적으로 `chore(deps): ...` 형식을 사용한다.

---

## 6. 설치

### Windows

```
py -m pip install --upgrade pip
py -m pip install pre-commit commitizen

git branch -m master main
git push -u origin main

py -m pre_commit install
py -m pre_commit install --hook-type commit-msg
```

### macOS / Linux

```
pip3 install pre-commit commitizen

git branch -m master main
git push -u origin main

pre-commit install
pre-commit install --hook-type commit-msg
```

---

## 7. 동작 확인

```
pre-commit run --all-files
echo "feat(backend): add login endpoint" > .git/COMMIT_EDITMSG
pre-commit run --hook-stage commit-msg commitizen --commit-msg-filename .git/COMMIT_EDITMSG
```

검증:

1. 잘못된 브랜치 → 실패
2. 잘못된 커밋 메시지 → `commit-msg` 훅에서 실패
3. 규칙 준수 → 성공

---

## 8. 권장 워크플로우

```
git checkout -b feature/login-api

git add .
git commit -m "feat(backend): add login endpoint"

git push origin feature/login-api
```

PR 생성 후 develop 또는 main에 merge.
