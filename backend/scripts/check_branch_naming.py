"""Branch naming convention enforcer (pre-commit hook).

Allowed patterns:
  - main
  - dev
  - release/<name>
  - <issueNo>-<type>-<slug>  (type: feat|fix|refactor|chore|docs|hotfix)

Examples:
  - 5-chore-project-setup
  - 42-feat-trash-detection-model
  - 99-hotfix-sensor-timeout
  - release/v1.0.0
"""

import re
import subprocess
import sys


ALLOWED_BRANCH_PATTERN = re.compile(
    r"^("
    r"main"
    r"|dev"
    r"|release/[a-z0-9._-]+"
    r"|\d+-(?:feat|fix|refactor|chore|docs|hotfix)-[a-z0-9._-]+"
    r")$"
)


def get_current_branch() -> str:
    result = subprocess.run(
        ["git", "branch", "--show-current"],
        check=False,
        capture_output=True,
        text=True,
    )

    if result.returncode != 0:
        print("Unable to determine the current git branch.", file=sys.stderr)
        sys.exit(result.returncode)

    branch = result.stdout.strip()
    if not branch:
        print("Detached HEAD detected. Skipping branch name validation.")
        sys.exit(0)

    return branch


def main() -> int:
    branch = get_current_branch()
    if ALLOWED_BRANCH_PATTERN.match(branch):
        print(f"Branch naming check passed: {branch}")
        return 0

    print(
        "Invalid branch name.\n"
        "Allowed formats:\n"
        "  - main\n"
        "  - dev\n"
        "  - release/<name>\n"
        "  - <issueNo>-<type>-<slug>\n"
        "      type: feat | fix | refactor | chore | docs | hotfix\n"
        "      Examples:\n"
        "        5-chore-project-setup\n"
        "        42-feat-trash-detection-model\n"
        "        99-hotfix-sensor-timeout\n"
        f"Current branch: {branch}",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())
