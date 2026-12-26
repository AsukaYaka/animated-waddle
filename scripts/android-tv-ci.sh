#!/usr/bin/env bash
set -euo pipefail

# Animated Android TV test build (supports Android 6.0/API 23 and newer), used by .github/workflows/android-tv-ci.yml.
# 单独放成脚本以便 workflow 保持短小, 并在同一个 job 内重试瞬态的仓库请求失败.

umask 077
cat > local.properties <<'LOCALPROPS'
sdk.dir=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
ani.android.abis=all
ani.enable.firebase=false
kotlin.native.ignoreDisabledTargets=true
jvm.toolchain.version=21
jvm.toolchain.vendor=Eclipse Adoptium
ani.repository=AsukaYaka/animated-waddle
ani.update.repository=AsukaYaka/animated-waddle
LOCALPROPS

# sdk.dir 需要展开环境变量, 上面的单引号 here-doc 不会展开, 这里补一次.
sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
sed -i "s|^sdk.dir=.*|sdk.dir=$sdk_dir|" local.properties

# Keep CI APKs upgradeable across Actions runs. The keystore is passed as an encrypted
# repository secret; local builds without the secret keep using the normal Android debug key.
if [[ -n "${ANDROID6_TEST_KEYSTORE_BASE64:-}" ]]; then
  test_keystore="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/animated-android-tv-test-signing.p12"
  printf '%s' "$ANDROID6_TEST_KEYSTORE_BASE64" | base64 --decode > "$test_keystore"
  chmod 600 "$test_keystore"
  {
    echo "signing_test_storeFile=$test_keystore"
    echo "signing_test_storePassword=${ANDROID6_TEST_KEYSTORE_PASSWORD:-}"
    echo "signing_test_keyAlias=${ANDROID6_TEST_KEY_ALIAS:-android6test}"
    echo "signing_test_keyPassword=${ANDROID6_TEST_KEY_PASSWORD:-${ANDROID6_TEST_KEYSTORE_PASSWORD:-}}"
    # The optimized CI variant is release-configured but uses the same private test key,
    # so later CI artifacts can update it without touching a user's production install.
    echo "signing_release_storeFile=$test_keystore"
    echo "signing_release_storePassword=${ANDROID6_TEST_KEYSTORE_PASSWORD:-}"
    echo "signing_release_keyAlias=${ANDROID6_TEST_KEY_ALIAS:-android6test}"
    echo "signing_release_keyPassword=${ANDROID6_TEST_KEY_PASSWORD:-${ANDROID6_TEST_KEYSTORE_PASSWORD:-}}"
  } >> local.properties
fi

# Keep Bangumi authentication available in CI artifacts just like release builds.
# The secrets are written only to the ignored local.properties file and never logged.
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
if [[ "${GITHUB_ACTIONS:-}" == true || -n "${DANDANPLAY_APP_ID:-}${DANDANPLAY_APP_SECRET:-}" ]]; then
  /usr/bin/python3 scripts/dandanplay-ci.py prepare
  unset DANDANPLAY_APP_ID DANDANPLAY_APP_SECRET
fi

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
    : "${ANDROID6_TEST_KEYSTORE_BASE64:?Release test APKs require the Android 6 CI signing keystore secret}"
    : "${ANDROID6_TEST_KEYSTORE_PASSWORD:?Release test APKs require the CI signing keystore password}"
    : "${BANGUMI_OAUTH_CLIENT_ID:?Release test APKs require the Bangumi OAuth client ID secret}"
    : "${BANGUMI_OAUTH_CLIENT_SECRET:?Release test APKs require the Bangumi OAuth client secret}"
    build_task=":app:android:assembleDefaultTvRelease"
    # CI 包与正式 Release 包同包名、同签名、versionCode 递增, 可直接覆盖安装正式版。
    # 不带 appIdSuffix, 确保 applicationId 与正式版一致 (io.github.asukayaka.animated.tv)。
    ;;
  *) echo "unsupported ANDROID_TV_BUILD_VARIANT: $build_variant" >&2; exit 1 ;;
esac

for attempt in 1 2 3; do
  if bash scripts/gradle-lock.sh "$build_task" \
      -Pani.android.legacy=true \
      -Pkotlin.compiler.execution.strategy=in-process \
      "${version_args[@]}" \
      --stacktrace \
      --console=plain \
      "-Dfile.encoding=UTF-8" \
      "-Dorg.gradle.jvmargs=-Xmx5g -Dkotlin.daemon.jvm.options=-Xmx5g" \
      "-Dorg.gradle.internal.repository.max.tentatives=10" \
      "-Dorg.gradle.internal.repository.initial.backoff=2000"; then
    exit 0
  fi
  if [ "$attempt" -lt 3 ]; then
    echo "Gradle attempt $attempt failed; retrying after 30s" >&2
    sleep 30
  fi
done
exit 1
