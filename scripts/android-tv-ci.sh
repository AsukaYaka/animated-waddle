#!/usr/bin/env bash
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
set -euo pipefail

# Animated Android TV test build (supports Android 6.0/API 23 and newer), used by .github/workflows/android-tv-ci.yml.
# 单独放成脚本以便 workflow 保持短小, Gradle 负责重试瞬态的仓库请求失败.

umask 077
cat > local.properties <<LOCALPROPS
sdk.dir=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
ani.android.abis=all
ani.enable.firebase=false
kotlin.native.ignoreDisabledTargets=true
jvm.toolchain.version=21
jvm.toolchain.vendor=Eclipse Adoptium
ani.repository=AsukaYaka/animated-waddle
ani.update.repository=AsukaYaka/animated-waddle
LOCALPROPS

# Optimized CI uses the test keystore, debug builds use the runner's debug signing config.
if [[ "${ANDROID_TV_BUILD_VARIANT:-debug}" == release ]]; then
  : "${ANDROID6_TEST_KEYSTORE_BASE64:?Missing CI signing keystore}"
  : "${ANDROID6_TEST_KEYSTORE_PASSWORD:?Missing CI keystore password}"
  test_keystore="${RUNNER_TEMP:?}/animated-android-tv-test-signing.p12"
  printf '%s' "$ANDROID6_TEST_KEYSTORE_BASE64" | base64 --decode > "$test_keystore"
  {
    echo "signing_test_storeFile=$test_keystore"
    echo "signing_test_storePassword=$ANDROID6_TEST_KEYSTORE_PASSWORD"
    echo "signing_test_keyAlias=${ANDROID6_TEST_KEY_ALIAS:-android6test}"
    echo "signing_test_keyPassword=${ANDROID6_TEST_KEY_PASSWORD:-$ANDROID6_TEST_KEYSTORE_PASSWORD}"
    echo "ani.android.ci.signing=true"
  } >> local.properties
fi
unset ANDROID6_TEST_KEYSTORE_BASE64 ANDROID6_TEST_KEYSTORE_PASSWORD ANDROID6_TEST_KEY_ALIAS ANDROID6_TEST_KEY_PASSWORD

# Keep Bangumi authentication available in CI artifacts just like release builds.
# Distributed OAuth client credentials are recoverable from the APK. See docs/contributing/building.md.
if [[ -n "${BANGUMI_OAUTH_CLIENT_ID:-}" ]]; then
  {
    echo "ani.bangumi.oauth.client.id=$BANGUMI_OAUTH_CLIENT_ID"
    echo "ani.bangumi.oauth.client.secret=${BANGUMI_OAUTH_CLIENT_SECRET:-}"
  } >> local.properties
fi
if [[ -n "${BANGUMI_OAUTH_RELAY_CLIENT_ID:-}" ]]; then
  {
    echo "ani.bangumi.oauth.relay.client.id=$BANGUMI_OAUTH_RELAY_CLIENT_ID"
    echo "ani.bangumi.oauth.relay.client.secret=${BANGUMI_OAUTH_RELAY_CLIENT_SECRET:-}"
  } >> local.properties
fi

# Only the config step needs the original credentials. Neither is passed to Gradle.
if [[ "${DANDANPLAY_ENABLED:-}" == true ]]; then
  /usr/bin/python3 scripts/dandanplay-ci.py prepare
fi
unset DANDANPLAY_APP_ID DANDANPLAY_APP_SECRET

version_args=()
if [[ -n "${ANDROID_TV_VERSION_NAME:-}" ]]; then
  version_args+=("-Pversion.name=${ANDROID_TV_VERSION_NAME}")
fi
if [[ -n "${ANDROID_TV_VERSION_CODE:-}" ]]; then
  version_args+=("-Pandroid.version.code=${ANDROID_TV_VERSION_CODE}")
fi

build_variant="${ANDROID_TV_BUILD_VARIANT:-debug}"
case "$build_variant" in
  debug) build_task=":app:android:assembleDefaultTvDebug" ;;
  release)
    : "${BANGUMI_OAUTH_CLIENT_ID:?Release test APKs require the Bangumi OAuth client ID secret}"
    : "${BANGUMI_OAUTH_CLIENT_SECRET:?Release test APKs require the Bangumi OAuth client secret}"
    build_task=":app:android:assembleDefaultTvRelease"
    ;;
  *) echo "unsupported ANDROID_TV_BUILD_VARIANT: $build_variant" >&2; exit 1 ;;
esac

unset BANGUMI_OAUTH_CLIENT_SECRET BANGUMI_OAUTH_RELAY_CLIENT_SECRET

bash scripts/build-tv-variant.sh "${ANI_ANDROID_VARIANT:-legacy}" "$build_task" \
      -Pkotlin.compiler.execution.strategy=in-process \
      "${version_args[@]}" \
      --stacktrace \
      --console=plain \
      "-Dfile.encoding=UTF-8" \
      "-Dorg.gradle.jvmargs=-Xmx5g -Dkotlin.daemon.jvm.options=-Xmx5g" \
      "-Dorg.gradle.internal.repository.max.tentatives=10" \
      "-Dorg.gradle.internal.repository.initial.backoff=2000"
