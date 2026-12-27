#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Validate a manually requested TV release before building or creating a tag."""
import json
import os
import re
import sys
import time

# The Android updater supports major versions below 6.
VERSION = re.compile(r"v?([0-5])\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})(?:-beta\.([1-9][0-9]{0,8}))?")


def version_key(match):
    major, minor, patch, beta = match.groups()
    return int(major), int(minor), int(patch), beta is None, int(beta or 0)


def validate(channel, version, releases):
    match = VERSION.fullmatch(version)
    if channel not in ("prerelease", "stable") or not match or bool(match[4]) != (channel == "prerelease"):
        raise ValueError("Use X.Y.Z-beta.N for prerelease or X.Y.Z for stable (major < 6, N starts at 1).")
    tag = "v" + version.removeprefix("v")
    for release in releases:
        previous = release["tag_name"]
        if previous == tag:
            raise ValueError("A release or draft already exists for this tag.")
        published = VERSION.fullmatch(previous)
        if not published or release["draft"]:
            continue
        # A pending beta for a later series does not block a stable patch.
        if channel == "stable" and release["prerelease"]:
            continue
        if version_key(published) >= version_key(match):
            raise ValueError("Version must be newer than the published versions in this channel.")
    return tag


if __name__ == "__main__":
    try:
        tag = validate(os.environ["CHANNEL"], os.environ["VERSION"], json.load(sys.stdin))
    except ValueError as error:
        sys.exit(f"::error::{error}")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"tag={tag}", file=output)
        print(f"version={tag[1:]}", file=output)
        print(f"code={int(time.time()) // 60}", file=output)
