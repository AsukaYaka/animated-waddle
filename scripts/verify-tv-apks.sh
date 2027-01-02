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
: "${ANDROID_TV_VERSION_NAME:?missing expected TV version}"
: "${ANDROID_TV_VERSION_CODE:?missing expected Android version code}"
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
  if ! grep -Fq "package: name='$package' " <<< "$info"; then
    echo "::error::Expected package $package in $apk"
    exit 1
  fi
  if ! grep -Fxq "sdkVersion:'$min_sdk'" <<< "$info"; then
    echo "::error::Expected minSdk $min_sdk in $apk"
    exit 1
  fi
  manifest=${info%%$'\n'*}
  if [[ "$manifest" != *" versionCode='$ANDROID_TV_VERSION_CODE'"* ||
        "$manifest" != *" versionName='${ANDROID_TV_VERSION_NAME}-tv'"* ]]; then
    echo "::error::Unexpected version in $apk ($manifest)"
    exit 1
  fi
  expected_abis="$abi"
  if [[ "$abi" == universal ]]; then expected_abis="arm64-v8a armeabi-v7a x86_64"; fi
  actual_abis="$(unzip -Z1 "$apk" | awk -F/ '/^lib\/[^/]+\/[^/]+\.so$/ {print $2}' | sort -u | paste -sd ' ' -)"
  if [[ "$actual_abis" != "$expected_abis" ]]; then
    echo "::error::Expected $expected_abis in $apk, found $actual_abis"
    exit 1
  fi
  echo "Verified $apk ($manifest, API $min_sdk, ABI $actual_abis, SHA-256 signer $signer)"
  sha256sum "$apk"
done
