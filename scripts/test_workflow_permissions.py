from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
WORKFLOWS = (
    ROOT / ".github" / "workflows" / "ci.yml",
    ROOT / ".github" / "workflows" / "deployment-config.yml",
)


def top_level_permissions(source: str) -> dict[str, str]:
    headers = re.findall(r"(?m)^permissions:[ \t]*$", source)
    if len(headers) != 1:
        raise AssertionError(
            "workflow must declare exactly one top-level permissions block"
        )
    if re.search(r"(?m)^[ \t]+permissions:[ \t]*$", source):
        raise AssertionError("job-level permissions overrides are not allowed")

    match = re.search(
        r"(?m)^permissions:[ \t]*\r?\n((?:^[ \t]+[a-z-]+:[ \t]*(?:read|write|none)[ \t]*\r?\n)+)",
        source,
    )
    if match is None:
        raise AssertionError("top-level permissions block must contain explicit scopes")

    entries = {}
    for line in match.group(1).splitlines():
        key, value = line.strip().split(":", 1)
        if key in entries:
            raise AssertionError(f"duplicate permissions scope: {key}")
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

    def test_duplicate_top_level_permissions_blocks_are_rejected(self):
        source = "permissions:\\n  contents: read\\npermissions:\\n  contents: write\\n"
        with self.assertRaisesRegex(AssertionError, "exactly one"):
            top_level_permissions(source)

    def test_job_level_permission_overrides_are_rejected(self):
        source = (
            "permissions:\\n  contents: read\\njobs:\\n  build:\\n"
            "    permissions:\\n      contents: write\\n"
        )
        with self.assertRaisesRegex(AssertionError, "job-level"):
            top_level_permissions(source)

    def test_duplicate_permission_scopes_are_rejected(self):
        source = "permissions:\\n  contents: read\\n  contents: write\\n"
        with self.assertRaisesRegex(AssertionError, "duplicate"):
            top_level_permissions(source)


if __name__ == "__main__":
    unittest.main()
