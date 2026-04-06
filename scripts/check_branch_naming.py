import re
import subprocess
import sys


ALLOWED_BRANCH_PATTERN = re.compile(
    r"^(main|develop|(?:feature|bugfix|hotfix|release|support)/[a-z0-9._-]+)$"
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
        "  - develop\n"
        "  - feature/<name>\n"
        "  - bugfix/<name>\n"
        "  - hotfix/<name>\n"
        "  - release/<name>\n"
        "  - support/<name>\n"
        f"Current branch: {branch}",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())
