# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Check release channel separation without building or publishing anything."""
from pathlib import Path
import runpy
import unittest

scripts = Path(__file__).parent
validate = runpy.run_path(str(scripts / "tv-release-version.py"))["validate"]
downloads = runpy.run_path(str(scripts / "generate-release-notes.py"))["build_download_section"]
with_version_code = runpy.run_path(str(scripts / "generate-release-notes.py"))["with_android_version_code"]


def published(version, draft=False):
    return {"tag_name": f"v{version}", "prerelease": "-" in version, "draft": draft}


class TvReleaseTest(unittest.TestCase):
    def test_release_notes_carry_verified_android_code(self):
        for code in (1, 29980800, 2**31 - 1):
            body = with_version_code("## 本次更新\n修复", code)
            self.assertTrue(body.startswith(f"<!-- animated-android-version-code: {code} -->\n"))
            self.assertIn("## 本次更新\n修复", body)
        for code in (0, -1, 2**31, True, "29980800"):
            with self.subTest(code=code), self.assertRaises(ValueError):
                with_version_code("notes", code)
        with self.assertRaises(ValueError):
            with_version_code(with_version_code("notes", 1), 2)

    def test_versions(self):
        releases = [published("1.0.3"), published("1.0.4-beta.9")]
        self.assertEqual(validate("prerelease", "1.0.4-beta.10", releases), "v1.0.4-beta.10")
        self.assertEqual(validate("stable", "v1.0.4", releases), "v1.0.4")
        self.assertEqual(validate("stable", "1.0.4", releases + [published("1.1.0-beta.1")]), "v1.0.4")
        with self.assertRaises(ValueError):
            validate("prerelease", "1.0.4-beta.10", releases + [published("1.0.4")])
        with self.assertRaises(ValueError):
            validate("stable", "1.0.4", releases + [published("1.0.4", draft=True)])

    def test_invalid_or_old_versions(self):
        for channel, version in [
            ("ci", "1.0.4"), ("stable", "1.0.4-beta.1"), ("prerelease", "1.0.4"),
            ("prerelease", "1.0.4-beta.0"), ("prerelease", "1.0.4-alpha1"),
            ("prerelease", "1.0.4-beta.2"), ("stable", "1.0.3"), ("stable", "1.0.2"),
            ("stable", "6.0.0"), ("stable", "01.0.4"), ("stable", "1.0.4\nfoo=bar"),
        ]:
            with self.subTest(channel=channel, version=version), self.assertRaises(ValueError):
                validate(channel, version, [published("1.0.3"), published("1.0.4-beta.10")])

    def test_signing_transition_warning_precedes_downloads(self):
        self.assertNotIn("无法直接覆盖安装", downloads("v1.0.3", "owner/repo"))
        for tag in ("v1.0.4-beta.1", "v1.0.4"):
            text = downloads(tag, "owner/repo")
            self.assertLess(text.index("无法直接覆盖安装"), text.index("## 下载"))
            self.assertIn("旧版普通设置备份", text)
            self.assertIn("播放记录和下载文件", text)
            self.assertIn("新版可勾选播放记录", text)

    def test_downloads(self):
        for version, label in [("1.0.6", "正式版"), ("1.0.6-beta.1", "预发布版")]:
            text = downloads(f"v{version}", "owner/repo")
            self.assertIn(label, text)
            self.assertEqual(text.count(f"/releases/download/v{version}/animated-{version}-"), 4)
            for abi in ("arm64-v8a", "armeabi-v7a", "x86_64", "universal"):
                self.assertEqual(text.count(f"animated-{version}-legacy-{abi}.apk"), 1)
            self.assertIn("GrahamZen/izuko-tv/releases/latest", text)


if __name__ == "__main__":
    unittest.main()
