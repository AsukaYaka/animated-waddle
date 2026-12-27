# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Prepare and check the Android dandanplay configuration on GitHub's Ubuntu runner."""

import argparse
import os
from pathlib import Path
from zipfile import ZipFile

from sealed_text import PURPOSE_APP_CONFIG, b64e, lines, open_token, read_props, seal, write_prop

PROPERTY = "ani.dandanplay.bundle"


def prepare():
    app_id = os.getenv("DANDANPLAY_APP_ID", "").strip()
    secret = os.getenv("DANDANPLAY_APP_SECRET", "").strip()
    if not app_id or not secret or not all(v.isascii() and v.isalnum() for v in (app_id, secret)):
        raise SystemExit("Set both DANDANPLAY_APP_ID and DANDANPLAY_APP_SECRET to valid application credentials.")
    # The app signs requests locally. Packaging both parts only avoids plain strings in
    # generated source and DEX. This key is unrelated to the remote lists configuration.
    key = b64e(os.urandom(32))
    plain = f"dandanplay.app.id={app_id}\ndandanplay.app.secret={secret}\n"
    token = seal(plain, key, PURPOSE_APP_CONFIG)
    if open_token(token, key, PURPOSE_APP_CONFIG) != plain:
        raise SystemExit("Could not verify the dandanplay bundle.")
    write_prop(PROPERTY, f"{key}:{token}")
    print("Prepared dandanplay application credentials.")


def verify(directory):
    bundle = read_props().get(PROPERTY, "")
    key, _, token = bundle.partition(":")
    config = dict(lines(open_token(token, key, PURPOSE_APP_CONFIG) or ""))
    secret = config.get("dandanplay.app.secret", "").encode()
    if not secret or not config.get("dandanplay.app.id"):
        raise SystemExit("Missing or invalid dandanplay bundle.")
    packages = sorted(directory.glob("*.apk"))
    if not packages:
        raise SystemExit("No APKs to check.")
    for apk in packages:
        found = False
        with ZipFile(apk) as package:
            for name in package.namelist():
                if name.startswith("classes") and name.endswith(".dex"):
                    dex = package.read(name)
                    if secret in dex:
                        raise SystemExit(f"{apk.name} contains the plain dandanplay secret.")
                    found |= bundle.encode() in dex
        if not found:
            raise SystemExit(f"{apk.name} is missing its dandanplay bundle.")
    print(f"Verified dandanplay configuration in {len(packages)} APK(s).")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("prepare")
    commands.add_parser("verify").add_argument("directory", type=Path)
    args = parser.parse_args()
    if args.command == "prepare":
        prepare()
    else:
        verify(args.directory)
