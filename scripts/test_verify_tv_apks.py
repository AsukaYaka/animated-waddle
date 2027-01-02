# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Exercise verify-tv-apks.sh with minimal APKs and a disposable signing key."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile


VERIFY = Path(__file__).with_name("verify-tv-apks.sh")
PACKAGE = "io.github.asukayaka.animated.tv"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64")
SPLITS = (*ABIS, "universal")


class VerifyTvApksTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        sdk = Path(os.environ["ANDROID_HOME"])
        cls.tools = sdk / "build-tools/36.0.0"
        cls.platform = sdk / "platforms/android-37.0/android.jar"
        temp = TemporaryDirectory()
        cls.addClassCleanup(temp.cleanup)
        cls.root = Path(temp.name)
        cls.key = cls.root / "test.p12"
        key_args = ["-keystore", cls.key, "-alias", "test", "-storepass", "testonly"]
        subprocess.run([
            "keytool", "-genkeypair", *key_args, "-dname", "CN=Test",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "2",
        ], check=True)
        cert = subprocess.check_output(["keytool", "-exportcert", *key_args])
        cls.digest = hashlib.sha256(cert).digest().hex(":").upper()
        cls.release = cls.root / "release"
        cls.release.mkdir()
        for split in SPLITS:
            cls.make_apk(cls.release, split)

    @classmethod
    def make_apk(cls, folder, split, *, variant="release", package=PACKAGE, sdk=23,
                 code=42, name="1.0.6-beta.1-tv", abis=None, signed=True):
        manifest = cls.root / "AndroidManifest.xml"
        manifest.write_text(f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
            package="{package}" android:versionCode="{code}" android:versionName="{name}">
            <uses-sdk android:minSdkVersion="{sdk}" android:targetSdkVersion="35"/>
            <application android:hasCode="false"/>
        </manifest>""", encoding="utf-8")
        apk = folder / f"android-default-tv-{split}-{variant}.apk"
        subprocess.run([
            cls.tools / "aapt2", "link", "-I", cls.platform, "--manifest", manifest, "-o", apk,
        ], check=True)
        if abis is None:
            abis = ABIS if split == "universal" else (split,)
        # The shell verifier checks library paths. ELF dependencies have a separate verifier.
        with ZipFile(apk, "a") as archive:
            for abi in abis:
                archive.writestr(f"lib/{abi}/libtest.so", b"fixture")
        if signed:
            subprocess.run([
                cls.tools / "apksigner", "sign", "--ks", cls.key, "--ks-pass", "pass:testonly",
                "--v4-signing-enabled", "false", apk,
            ], check=True)

    def setUp(self):
        temp = TemporaryDirectory(dir=self.root)
        self.addCleanup(temp.cleanup)
        self.out = shutil.copytree(self.release, Path(temp.name) / "apk output")

    def verify(self, variant="release", ci=False, digest=None, error=None):
        env = dict(os.environ, ANDROID_TV_VERSION_NAME="1.0.6-beta.1", ANDROID_TV_VERSION_CODE="42")
        if variant == "debug":
            env.pop("EXPECTED_CERT_SHA256", None)
        else:
            env["EXPECTED_CERT_SHA256"] = self.digest if digest is None else digest
        cmd = ["bash", VERIFY, self.out, variant, "23"]
        if ci:
            cmd.append("ci")
        result = subprocess.run(cmd, env=env, text=True, capture_output=True)
        log = result.stdout + result.stderr
        if error is None:
            self.assertEqual(result.returncode, 0, log)
            for split in SPLITS:
                self.assertIn(f"Verified {self.out}/android-default-tv-{split}-{variant}.apk ", log)
        else:
            self.assertEqual(result.returncode, 1, log)
            self.assertIn(error, log)

    def test_release_accepts_all_splits_and_formatted_fingerprint(self):
        self.verify()

    def test_ci_and_debug_packages(self):
        for variant, suffix in [("release", ".ci"), ("debug", ".debug2")]:
            with self.subTest(variant=variant):
                for apk in self.out.glob("*.apk"):
                    apk.unlink()
                for split in SPLITS:
                    self.make_apk(self.out, split, variant=variant, package=PACKAGE + suffix)
                self.verify(variant, ci=True)

    def test_release_rejects_ci_package(self):
        self.make_apk(self.out, ABIS[0], package=PACKAGE + ".ci")
        self.verify(error=f"Expected package {PACKAGE} in")

    def test_ci_rejects_release_package(self):
        self.verify(ci=True, error=f"Expected package {PACKAGE}.ci in")

    def test_rejects_higher_min_sdk(self):
        self.make_apk(self.out, ABIS[0], sdk=27)
        self.verify(error="Expected minSdk 23 in")

    def test_rejects_mixed_versions(self):
        for change in [dict(code=421), dict(name="1.0.6-beta.1")]:
            with self.subTest(change=change):
                self.make_apk(self.out, ABIS[0], **change)
                self.verify(error="Unexpected version")

    def test_rejects_untrusted_or_invalid_fingerprint(self):
        self.verify(digest="00" * 32, error="Unexpected signing certificate")
        self.verify(digest="abcd", error="Invalid signer certificate fingerprint")

    def test_rejects_unsigned_apk(self):
        self.make_apk(self.out, ABIS[0], signed=False)
        self.verify(error="DOES NOT VERIFY")

    def test_rejects_extra_or_missing_apk(self):
        extra = self.out / "extra.apk"
        extra.touch()
        self.verify(error="Expected exactly four APKs")
        extra.unlink()
        next(self.out.glob("*.apk")).unlink()
        self.verify(error="Expected exactly four APKs")

    def test_rejects_mislabeled_split(self):
        self.make_apk(self.out, "arm64-v8a", abis=("armeabi-v7a",))
        self.verify(error="found armeabi-v7a")

    def test_rejects_incomplete_universal_even_after_three_valid_splits(self):
        self.make_apk(self.out, "universal", abis=ABIS[:2])
        self.verify(error="universal-release.apk, found arm64-v8a armeabi-v7a")


if __name__ == "__main__":
    unittest.main()
