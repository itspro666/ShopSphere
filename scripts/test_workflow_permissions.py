from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
WORKFLOWS = (
    ROOT / ".github" / "workflows" / "ci.yml",
    ROOT / ".github" / "workflows" / "deployment-config.yml",
)


def top_level_permissions(source: str) -> dict[str, str]:
    match = re.search(
        r"(?m)^permissions:\s*\n((?:^[ \t]+[a-z-]+:\s*(?:read|write|none)\s*\n)+)",
        source,
    )
    if match is None:
        raise AssertionError("workflow must declare explicit top-level permissions")
    entries = {}
    for line in match.group(1).splitlines():
        key, value = line.strip().split(":", 1)
        entries[key] = value.strip()
    return entries


class WorkflowPermissionsTest(unittest.TestCase):
    def test_ci_workflows_use_only_read_only_repository_contents(self):
        for workflow in WORKFLOWS:
            with self.subTest(workflow=workflow.name):
                permissions = top_level_permissions(
                    workflow.read_text(encoding="utf-8")
                )
                self.assertEqual(
                    {"contents": "read"},
                    permissions,
                    "CI workflows must not receive write or unrelated token permissions",
                )


if __name__ == "__main__":
    unittest.main()
