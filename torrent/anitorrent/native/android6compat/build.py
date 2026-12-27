#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Build the API 23 native AAR, or inspect the libraries in packaged APKs."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


HERE = Path(__file__).resolve().parent
ARTIFACT = "anitorrent-native-android"
REPO = HERE.parent / "repo/org/openani/anitorrent" / ARTIFACT
BASE = "0.2.0-izuko8"
VERSION = BASE + "-android6.2"
TARGETS = {
    "armeabi-v7a": "armv7a-linux-androideabi",
    "arm64-v8a": "aarch64-linux-android",
    "x86": "i686-linux-android",
    "x86_64": "x86_64-linux-android",
}
SHIM = "libandroid6compat.so"
CONSUMERS = ("libanitorrent.so", "libtorrent-rasterbar.so")
EXPORTS = ("getifaddrs", "freeifaddrs", "__pwrite_chk")


def verify(lib):
    info = subprocess.check_output(["readelf", "-W", "--dyn-syms", "-d", lib], text=True)
    if re.search(r"\bUND\s+\S+@LIBC_[N-Z]", info):
        raise SystemExit(f"{lib}: requires Android 7+ libc symbols")
    if lib.name == SHIM:
        for name in EXPORTS:
            if not re.search(rf"\bGLOBAL\s+DEFAULT\s+\d+\s+{name}$", info, re.M):
                raise SystemExit(f"{lib}: missing {name}")
    else:
        if f"Shared library: [{SHIM}]" not in info:
            raise SystemExit(f"{lib}: missing dependency on {SHIM}")
        required = ("__pwrite_chk",) if lib.name == "libanitorrent.so" else ("getifaddrs", "freeifaddrs")
        for name in required:
            if not re.search(rf"\bUND\s+{name}\s*$", info, re.M):
                raise SystemExit(f"{lib}: expected an unversioned reference to {name}")


def build(ndk, work):
    clang, = (ndk / "toolchains/llvm/prebuilt").glob("*/bin/clang")
    target = REPO / VERSION / f"{ARTIFACT}-{VERSION}.aar"
    with ZipFile(REPO / BASE / f"{ARTIFACT}-{BASE}.aar") as base, ZipFile(work / target.name, "w") as out:
        def write(name, data):
            info = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.compress_type = ZIP_DEFLATED
            out.writestr(info, data)

        for name in sorted(base.namelist()):
            if not name.startswith("jni/"):
                write(name, base.read(name))
        for abi, triple in TARGETS.items():
            folder = work / abi
            folder.mkdir()
            subprocess.run([
                clang, f"--target={triple}23", "-std=c11", "-D_GNU_SOURCE", "-O2", "-Wall", "-Werror",
                "-fPIC", "-shared", "-Wl,--no-undefined,-z,relro,-z,now,-z,max-page-size=16384",
                f"-Wl,-soname,{SHIM}", HERE / "android6compat.c", "-ldl", "-o", folder / SHIM,
            ], check=True)
            for name in CONSUMERS:
                lib = folder / name
                lib.write_bytes(base.read(f"jni/{abi}/{name}"))
                # Unversion just the three imports supplied by our shim. Keep
                # all other bionic version requirements intact.
                subprocess.run([
                    "patchelf", "--add-needed", SHIM,
                    *(arg for sym in EXPORTS for arg in ("--clear-symbol-version", sym)), lib,
                ], check=True)
            for name in (*CONSUMERS, SHIM):
                lib = folder / name
                verify(lib)
                write(f"jni/{abi}/{name}", lib.read_bytes())
            print(f"Verified API 23 native dependencies for {abi}")
    (work / target.name).replace(target)
    print(f"Created {target.name}")


def verify_apks(folder, work):
    apks = sorted(folder.glob("*.apk"))
    if not apks:
        raise SystemExit(f"No APKs found in {folder}")
    for apk in apks:
        with ZipFile(apk) as archive:
            abis = {p.split("/")[1] for p in archive.namelist() if p.startswith("lib/") and p.endswith(".so")}
            split = apk.stem.removesuffix("-release").removesuffix("-debug").removeprefix("android-default-tv-")
            expected = {"arm64-v8a", "armeabi-v7a", "x86_64"} if split == "universal" else {split}
            if abis != expected or not abis.issubset(TARGETS):
                raise SystemExit(f"{apk.name}: expected {expected}, found {abis}")
            for abi in sorted(abis):
                for name in (*CONSUMERS, SHIM):
                    lib = work / name
                    lib.write_bytes(archive.read(f"lib/{abi}/{name}"))
                    verify(lib)
                print(f"Verified {apk.name} ({abi})")


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--ndk", type=Path, default=os.environ.get("ANDROID_NDK_HOME"))
    args.add_argument("--verify-apks", type=Path)
    options = args.parse_args()
    if options.verify_apks:
        with tempfile.TemporaryDirectory() as work:
            verify_apks(options.verify_apks, Path(work))
    else:
        if not options.ndk:
            args.error("pass --ndk or set ANDROID_NDK_HOME")
        with tempfile.TemporaryDirectory(dir=REPO / VERSION) as work:
            build(options.ndk, Path(work))


if __name__ == "__main__":
    main()
