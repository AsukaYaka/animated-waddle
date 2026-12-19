#!/usr/bin/env bash
set -euo pipefail

# 把 Android 6 (API 23) 测试包发布成一个 GitHub Release, 让应用内更新能通过
# GitHub API / jsDelivr / ghfast 及下载镜像 (github-download-mirrors.json) 发现并安装.
#
# 需要的环境变量:
#   GH_TOKEN           有 contents: write 权限的 token (Actions 里是 github.token)
#   GITHUB_REPOSITORY  owner/repo
#   VERSION_NAME       本次构建的 versionName, 如 1.0.1-alpha20261219.050489726917
#   VERSION_CODE       本次构建的 versionCode (单调递增的整数)
#   GITHUB_SHA         构建所用提交 (tag 指向它)
#
# 资产命名与 app 里的 UpdateChecker.releaseApkAssets / pickInstallableApks 对齐:
#   izuko-<version>-legacy-<abi>.apk  (+ 同名 .sha1)
# 其中 <abi> 取自 Gradle 产物名 android-default-tv-<abi>-debug.apk.

: "${GH_TOKEN:?GH_TOKEN is required}"
: "${GITHUB_REPOSITORY:?GITHUB_REPOSITORY is required}"
: "${VERSION_NAME:?VERSION_NAME is required}"
: "${VERSION_CODE:?VERSION_CODE is required}"

TAG="v${VERSION_NAME}"
APK_DIR="app/android/build/outputs/apk/defaultTv/debug"
shopt -s nullglob
apks=("$APK_DIR"/*.apk)
shopt -u nullglob
if [ "${#apks[@]}" -eq 0 ]; then
  echo "android6-publish-release: no APKs in $APK_DIR" >&2
  exit 1
fi

out_dir="build/android6-release"
rm -rf "$out_dir"
mkdir -p "$out_dir"

assets=()
for apk in "${apks[@]}"; do
  base="$(basename "$apk")"
  # android-default-tv-<abi>-debug.apk -> <abi>
  abi="${base#android-default-tv-}"
  abi="${abi%-debug.apk}"
  if [ "$abi" = "$base" ]; then
    echo "android6-publish-release: unexpected APK name $base" >&2
    exit 1
  fi
  asset="izuko-${VERSION_NAME}-legacy-${abi}.apk"
  cp "$apk" "$out_dir/$asset"
  # .sha1 旁边文件: 应用在镜像回落 (拿不到 GitHub 接口的 sha256) 时用它校验
  sha1sum "$out_dir/$asset" | awk '{print $1}' > "$out_dir/$asset.sha1"
  assets+=("$out_dir/$asset" "$out_dir/$asset.sha1")
  echo "android6-publish-release: $base -> $asset ($(wc -c < "$apk") bytes)"
done

notes="Android 6 测试包 ${VERSION_NAME} (versionCode ${VERSION_CODE})。
由 GitHub Actions 自动构建，应用内「检查更新」选择测试版或稳定版均可发现。"

if gh release view "$TAG" --repo "$GITHUB_REPOSITORY" >/dev/null 2>&1; then
  gh release edit "$TAG" --repo "$GITHUB_REPOSITORY" \
    --title "Izuko TV Android 6 Test ${VERSION_NAME}" \
    --notes "$notes" \
    --prerelease=false --latest=false
else
  gh release create "$TAG" --repo "$GITHUB_REPOSITORY" \
    --target "${GITHUB_SHA:-main}" \
    --title "Izuko TV Android 6 Test ${VERSION_NAME}" \
    --notes "$notes" \
    --prerelease=false --latest=false
fi
gh release upload "$TAG" "${assets[@]}" --repo "$GITHUB_REPOSITORY" --clobber

echo "android6-publish-release: https://github.com/$GITHUB_REPOSITORY/releases/tag/$TAG"
