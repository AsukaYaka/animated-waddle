#!/usr/bin/env bash
set -u

# Android 6 (API 23) TV debug test build, used by .github/workflows/android6-test3.yml.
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

# 可选的外部服务凭据: 仓库没有配置 secret 时为空, 相应功能会在应用里提示未配置.
{
  echo "ani.bangumi.oauth.client.id=${BANGUMI_OAUTH_CLIENT_ID:-}"
  echo "ani.bangumi.oauth.client.secret=${BANGUMI_OAUTH_CLIENT_SECRET:-}"
  echo "ani.bangumi.oauth.relay.client.id=${BANGUMI_OAUTH_RELAY_CLIENT_ID:-}"
  echo "ani.bangumi.oauth.relay.client.secret=${BANGUMI_OAUTH_RELAY_CLIENT_SECRET:-}"
} >> local.properties

# Keep the debug package upgradeable across Actions runs. The keystore is passed as
# an encrypted repository secret; local builds without the secret keep using the
# normal Android debug key.
if [[ -n "${ANDROID6_TEST_KEYSTORE_BASE64:-}" ]]; then
  test_keystore="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/izuko-android6-test-signing.p12"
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
if [[ -n "${ANDROID6_VERSION_NAME:-}" ]]; then
  version_args+=("-Pversion.name=${ANDROID6_VERSION_NAME}")
fi
if [[ -n "${ANDROID6_VERSION_CODE:-}" ]]; then
  version_args+=("-Pandroid.version.code=${ANDROID6_VERSION_CODE}")
fi

for attempt in 1 2 3; do
  if ./gradlew :app:android:assembleDefaultTvDebug \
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
