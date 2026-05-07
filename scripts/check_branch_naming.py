import re
import subprocess
import sys


ALLOWED_BRANCH_PATTERN = re.compile(
    r"^("
    r"main"
    r"|dev"
    r"|release/[a-z0-9.\-]+"
    r"|(?:S14P31C205-)?\d+-(feat|fix|refactor|hotfix)-[a-z0-9\-]+"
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
        "  - release/<version>                (e.g. release/v1.0.0)\n"
        "  - <issue>-<type>-<slug>            (e.g. 42-feat-trash-detection-model)\n"
        "  - S14P31C205-<issue>-<type>-<slug> (e.g. S14P31C205-680-feat-rtabmap-map-merge)\n"
        "      type: feat | fix | refactor | hotfix\n"
        "      slug: lowercase letters, digits, hyphens\n"
        f"Current branch: {branch}",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())
