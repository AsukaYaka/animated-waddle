#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""为 GitHub Release 生成更新日志正文（Markdown）。

用法（CI 内）:
    python3 scripts/generate-release-notes.py --tag v1.0.3 --out release-notes.md

优先级:
1. 仓库内 `docs/releases/<tag>.md`（如 `docs/releases/v1.0.3.md`）存在时，作为「## 本次更新」的精修说明正文；
   若其中没有 `## ` 二级标题，会自动包一层 `## 本次更新`，保证应用内更新弹窗能从该标题切出正文。
2. 没有手动说明文件时，优先调用 GitHub `generate-notes` 接口生成 PR / 贡献者更新说明；
   接口失败时回退到 `git log <上一正式版标签>..HEAD` 的提交列表。
"""

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request


def gh_request(path: str, token: str, method: str = "GET", body: dict | None = None):
    url = f"https://api.github.com{path}"
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {token}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def parse_version(tag: str) -> tuple[int, ...]:
    parts = tag.lstrip("v").split("-")[0].split(".")
    nums = []
    for p in parts:
        try:
            nums.append(int(p))
        except ValueError:
            nums.append(0)
    return tuple(nums)


def find_previous_release_tag(repo: str, tag: str, token: str) -> str | None:
    """找出当前 tag 之前最近一个非草稿、非预发布的正式版标签。"""
    try:
        releases = gh_request(f"/repos/{repo}/releases?per_page=50", token) if token else []
    except (urllib.error.URLError, TimeoutError) as exc:
        print(f"warn: failed to list releases: {exc}", file=sys.stderr)
        releases = []
    current_ver = parse_version(tag)
    candidates = []
    for r in releases:
        t = r.get("tag_name", "")
        if not t or r.get("draft") or r.get("prerelease"):
            continue
        if not re.match(r"^v?\d+\.\d+\.\d+$", t):
            continue
        if parse_version(t) < current_ver:
            candidates.append(t)
    if candidates:
        candidates.sort(key=parse_version, reverse=True)
        return candidates[0]

    # API 不可用时回退本地 git tag
    try:
        out = subprocess.check_output(
            ["git", "tag", "--list", "v*", "--sort=-version:refname"],
            text=True,
        ).splitlines()
        for t in out:
            t = t.strip()
            if t and t != tag and re.match(r"^v?\d+\.\d+\.\d+$", t) and parse_version(t) < current_ver:
                return t
    except subprocess.CalledProcessError:
        pass
    return None


def git_commit_bullets(previous_tag: str | None) -> str:
    rev = f"{previous_tag}..HEAD" if previous_tag else "HEAD"
    try:
        lines = subprocess.check_output(
            ["git", "log", "--no-merges", "--pretty=format:- %s", "-n", "80", rev],
            text=True,
        ).strip()
        return lines or "- 维护与稳定性改进"
    except subprocess.CalledProcessError:
        return "- 维护与稳定性改进"


def build_download_section(tag: str, repo: str) -> str:
    ver = tag.removeprefix("v")
    base = f"https://github.com/{repo}/releases/download/{tag}/animated-{ver}"
    channel = "预发布版" if "-beta." in ver else "正式版"
    migration = ""
    if parse_version(tag) >= (1, 0, 4):
        migration = """> [!WARNING]
> **从 1.0.3 或使用旧签名的同包名测试版迁移**　签名不同，无法直接覆盖安装。卸载会清除应用数据，请先导出设置并另存需要保留的数据，确认备份可用后再卸载旧版、安装新版并重新登录。旧版普通设置备份不含登录凭据、代理、播放记录和下载文件。新版可勾选播放记录和订阅，手动导出的数据源可能含私人信息，请勿分享。独立包名的 Animated CI 可与新版共存。

"""
    return f"""{migration}## 下载

Android TV {channel}安装包（应用 ID `io.github.asukayaka.animated.tv`，Android 6.0 及以上）：

| 安装包 | 适用设备 | 下载 |
| --- | --- | --- |
| legacy-universal | 不确定架构时选这个 | [GitHub]({base}-legacy-universal.apk) |
| legacy-arm64-v8a | 64 位 ARM 系统 | [GitHub]({base}-legacy-arm64-v8a.apk) |
| legacy-armeabi-v7a | 32 位 ARM 系统 | [GitHub]({base}-legacy-armeabi-v7a.apk) |
| legacy-x86_64 | x86_64 系统 | [GitHub]({base}-legacy-x86_64.apk) |

Animated 仅提供 Android 6.0 及以上系统通用的 `legacy` 兼容包。需要常规包请前往[上游 Izuko TV](https://github.com/GrahamZen/izuko-tv/releases/latest)。上游应用单独安装，数据独立。

Android 8.1 及以上设备从 Animated 1.0.5 或更早版本升级时，旧版可能检查不到兼容包。请手动下载覆盖安装一次。1.0.3 及旧签名用户请先看上方迁移说明。
"""


def normalize_manual_notes(text: str) -> str:
    text = text.strip()
    if not text:
        return ""
    if re.search(r"(?m)^##\s+", text):
        return text
    return "## 本次更新\n\n" + text


def with_android_version_code(body: str, code: int) -> str:
    """Attach the version code verified against every published APK."""
    if type(code) is not int or not 1 <= code <= 2**31 - 1:
        raise ValueError("Android version code must be a positive signed 32-bit integer")
    if "<!-- animated-android-version-code:" in body:
        raise ValueError("Release notes already contain Android version code metadata")
    return f"<!-- animated-android-version-code: {code} -->\n\n{body}"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True, help="Release 标签，如 v1.0.3")
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", "AsukaYaka/animated-waddle"))
    parser.add_argument("--out", required=True, help="输出的 Markdown 文件路径")
    parser.add_argument("--android-version-code", type=int, help="四个发布 APK 经校验的 versionCode")
    parser.add_argument("--notes-dir", default="docs/releases", help="手动更新日志目录")
    args = parser.parse_args()

    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    repo = args.repo
    tag = args.tag
    ver = tag.removeprefix("v")

    previous_tag = find_previous_release_tag(repo, tag, token) if token else None
    if not previous_tag:
        previous_tag = find_previous_release_tag(repo, tag, "")

    manual_path = os.path.join(args.notes_dir, f"{tag}.md")
    manual_body = ""
    if os.path.isfile(manual_path):
        with open(manual_path, encoding="utf-8") as f:
            manual_body = normalize_manual_notes(f.read())
        print(f"Using curated release notes from {manual_path}")

    auto_body = ""
    if token:
        try:
            payload = {"tag_name": tag}
            if previous_tag:
                payload["previous_tag_name"] = previous_tag
            generated = gh_request(f"/repos/{repo}/releases/generate-notes", token, "POST", payload)
            auto_body = (generated.get("body") or "").strip()
        except (urllib.error.URLError, TimeoutError) as exc:
            print(f"warn: generate-notes API failed: {exc}", file=sys.stderr)
    if not auto_body:
        auto_body = git_commit_bullets(previous_tag)

    parts = [
        f"# Animated {ver}",
        "",
        build_download_section(tag, repo).rstrip(),
        "",
    ]

    if manual_body:
        parts += [manual_body, "", "---", "", "### 提交记录（自动汇总）", "", auto_body]
    else:
        # 保证正文带「## 本次更新」，应用内更新弹窗 Changelog 按此标题截取正文。
        cleaned = re.sub(r"(?m)^##\s*What's Changed\s*$", "## 本次更新", auto_body)
        if not re.search(r"(?m)^##\s+", cleaned):
            cleaned = "## 本次更新\n\n" + cleaned
        parts.append(cleaned)

    if previous_tag:
        parts += [
            "",
            f"**Full Changelog**: https://github.com/{repo}/compare/{previous_tag}...{tag}",
        ]
    parts.append("")

    body = "\n".join(parts)
    if args.android_version_code is not None:
        body = with_android_version_code(body, args.android_version_code)
    with open(args.out, "w", encoding="utf-8") as f:
        f.write(body)
    print(f"Wrote {args.out} ({len(body)} chars), previous_tag={previous_tag}")


if __name__ == "__main__":
    main()
