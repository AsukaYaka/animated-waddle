#!/usr/bin/env bash
set -u

# Animated Android TV test build (supports Android 6.0/API 23 and newer), used by .github/workflows/android-tv-ci.yml.
# 单独放成脚本以便 workflow 保持短小, 并在同一个 job 内重试瞬态的仓库请求失败.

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

# Keep the debug package upgradeable across Actions runs. The keystore is passed as
# an encrypted repository secret; local builds without the secret keep using the
# normal Android debug key.
if [[ -n "${ANDROID6_TEST_KEYSTORE_BASE64:-}" ]]; then
  test_keystore="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/animated-android-tv-test-signing.p12"
  printf '%s' "$ANDROID6_TEST_KEYSTORE_BASE64" | base64 --decode > "$test_keystore"
  chmod 600 "$test_keystore"
  {
    echo "signing_test_storeFile=$test_keystore"
    echo "signing_test_storePassword=${ANDROID6_TEST_KEYSTORE_PASSWORD:-}"
    echo "signing_test_keyAlias=${ANDROID6_TEST_KEY_ALIAS:-android6test}"
    echo "signing_test_keyPassword=${ANDROID6_TEST_KEY_PASSWORD:-${ANDROID6_TEST_KEYSTORE_PASSWORD:-}}"
  } >> local.properties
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
  release) build_task=":app:android:assembleDefaultTvRelease" ;;
  *) echo "unsupported ANDROID_TV_BUILD_VARIANT: $build_variant" >&2; exit 1 ;;
esac

for attempt in 1 2 3; do
  if bash scripts/gradle-lock.sh "$build_task" \
      -Pani.android.legacy=true \
      "${version_args[@]}" \
      --stacktrace \
      --console=plain \
      "-Dfile.encoding=UTF-8" \
      "-Dorg.gradle.jvmargs=-Xmx8g" \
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
