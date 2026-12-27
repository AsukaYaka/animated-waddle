#!/usr/bin/env bash
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
set -euo pipefail
export LC_ALL=C
out=${1:?expected APK output directory}
variant=${2:?expected build variant}
min_sdk=${3:?expected minimum SDK}
tools="$ANDROID_HOME/build-tools/36.0.0"
package=io.github.asukayaka.animated.tv
case "$variant" in
  debug) package+=.debug2 ;;
  release)
    if [[ "${4:-}" == ci ]]; then package+=.ci; fi
    expected=${EXPECTED_CERT_SHA256:?missing expected signer certificate digest}
    expected=${expected//:/}
    [[ "$expected" =~ ^[0-9a-fA-F]{64}$ ]] || { echo "::error::Invalid signer certificate fingerprint"; exit 1; }
    ;;
  *) exit 1 ;;
esac
apks=("$out"/*.apk)
[[ ${#apks[@]} == 4 ]] || { echo "::error::Expected exactly four APKs"; exit 1; }
for abi in arm64-v8a armeabi-v7a x86_64 universal; do
  apk="$out/android-default-tv-$abi-$variant.apk"
  certs="$("$tools/apksigner" verify --min-sdk-version "$min_sdk" --print-certs "$apk")"
  signer="$(sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' <<< "$certs")"
  if [[ "$variant" == release && "${signer,,}" != "${expected,,}" ]]; then
    echo "::error::Unexpected signing certificate for $apk"
    exit 1
  fi
  info="$("$tools/aapt" dump badging "$apk")"
  grep -Fq "package: name='$package' " <<< "$info"
  grep -Fxq "sdkVersion:'$min_sdk'" <<< "$info"
  echo "Verified $apk ($package, API $min_sdk, SHA-256 signer $signer)"
  sha256sum "$apk"
done
