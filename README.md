# Animated

**Animated**（原 [Izuko TV](https://github.com/GrahamZen/izuko-tv)）是面向 **Android 6.0（API 23）及以上 Android TV** 的动漫播放客户端。支持番剧检索与追番、多视频源聚合、弹幕、离线缓存、Bangumi 同步、网盘 / WebDAV 数据源、手机 Web 控制台和安装助手。

本仓库的直接上游是 [GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv)，最终上游是
[open-ani/animeko](https://github.com/open-ani/animeko)。本仓库与 OpenAni、GrahamZen 均无隶属关系，
问题请反馈到本仓库，不要打扰上游。项目使用 [GNU Affero General Public License v3.0](LICENSE.txt) 发布，
完整源代码即本仓库。

---

## 下载与发布

- **正式版 Release**：只发布正式版本，下载 `animated-<版本>-<abi>.apk` 或 `animated-<版本>-legacy-<abi>.apk`。
  - 支持 Android 6.0 及以上 Android TV；Android 6.0–8.0 使用带 `legacy` 的兼容包。
  - 按设备架构选择 `arm64-v8a`、`armeabi-v7a`、`x86_64` 或 `universal`（不确定时选 `universal`）。
- **测试包**：不创建 GitHub Release，由 `.github/workflows/android-tv-ci.yml` 构建后直接上传为 Actions artifact（`animated-android-tv-<版本>`，保留 30 天）。测试包使用固定测试签名，需要从 Actions artifact 下载安装；应用内「检查更新」按设置的更新通道检查正式 Release，不用于获取测试 artifact。

---

## 主要功能

- Bangumi 条目同步、追番、观看进度与弹幕播放
- 多视频源聚合、网盘 / WebDAV / 本地文件夹（Android 6/7 的 BT / 磁力播放受原生库限制）
- 手机扫码 Web 控制台、安装助手、自动更新与下载镜像
- Android 6.0（API 23）兼容：TLS 根证书、WebView 回调、DNS 与文件操作兼容

---

## 已知限制

- Android 6.0（API 23）上磁力 / BT 播放仍不可用：`libanitorrent.so`、`libtorrent-rasterbar.so` 按 API 24 目标构建，Android 6 缺少 `__pwrite_chk`、`__pread_chk`、`getifaddrs`、`if_nameindex`、`if_nametoindex` 等符号，加载时会报 `UnsatisfiedLinkError`；在线源与网盘等其他功能不受这一条限制。
- Android 6 上 BT 引擎运行在应用进程内，退到后台更容易被系统回收；部分旧 WebView 页面与证书链也可能不兼容。
- 当前 CI 构建的是 Android TV debug 测试包；正式版 Release 由 `vX.Y.Z` 正式 tag 触发构建。

---

## 构建方法

### 环境要求

- JDK 21
- Android SDK：`compileSdk 37`、`build-tools 36.0.0`、`platform-tools`
- 仓库使用 Gradle Wrapper（`./gradlew`），首次构建需要能访问 Maven / Google / JetBrains 仓库

### 1. 克隆与配置

```bash
git clone https://github.com/AsukaYaka/animated-waddle.git
cd animated-waddle
```

`local.properties` 示例：

```properties
sdk.dir=/path/to/android-sdk
ani.repository=AsukaYaka/animated-waddle
ani.update.repository=AsukaYaka/animated-waddle
ani.update.asset.prefix=animated
```

### 2. 本地构建 TV debug 包

```bash
./scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Dorg.gradle.jvmargs=-Xmx8g
```

产物位置：

```text
app/android/build/outputs/apk/defaultTv/debug/android-default-tv-<abi>-debug.apk
```

本地 CI 脚本：

```bash
export ANDROID_HOME=/path/to/android-sdk
bash scripts/android-tv-ci.sh
```

### 3. GitHub Actions

`.github/workflows/android-tv-ci.yml` 在 `main` 分支推送或手动 `workflow_dispatch` 时运行：

- 构建任务：`bash scripts/android-tv-ci.sh`
- 产物：`app/android/build/outputs/apk/defaultTv/debug/*.apk`
- artifact 名称：`animated-android-tv-<versionName>`，包含重命名后的 `animated-<versionName>-legacy-<abi>.apk`
- 需要的 Actions secrets：固定测试签名
  `ANDROID6_TEST_KEYSTORE_BASE64`、`ANDROID6_TEST_KEYSTORE_PASSWORD`、`ANDROID6_TEST_KEY_ALIAS`、
  `ANDROID6_TEST_KEY_PASSWORD`（未配置时退回 Android 默认 debug 签名）

每次构建的版本号随 run 变化：

- `versionName = 1.0.1-alpha<UTC yyyyMMdd>.<GITHUB_RUN_ID 补零 12 位>`
- `versionCode = UTC 纪元分钟数`

测试包只上传到 [Actions CI](https://github.com/AsukaYaka/animated-waddle/actions/workflows/android-tv-ci.yml) 的 artifact；下载需要登录 GitHub。正式版 Release 的 tag 使用 `v主版本.次版本.修订号`，例如 `v1.0.0`、`v2.3.4`；带 `alpha`、`beta` 或 `rc` 后缀的预发布版本仅用于测试，不发布到 Release。

---

## 关键文件

| 路径 | 作用 |
|---|---|
| `scripts/android-tv-ci.sh` | CI / 本地 Android TV 构建脚本 |
| `.github/workflows/android-tv-ci.yml` | Android TV 测试包 CI（artifact only） |
| `app/shared/ui-settings/.../UpdateChecker.kt` | 应用内更新检查与包选择 |
| `app/shared/app-platform/.../AniBuildConfig.kt` | 构建配置、仓库与更新前缀 |
| `scripts/publish-installer.sh` | 安装助手构建脚本 |
| `FORK.md` | 与上游 Izuko / Animeko 的差异说明 |

---

## 上游与许可证

- 本项目上游：[GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv)
- 最终上游：[open-ani/animeko](https://github.com/open-ani/animeko)
- 许可证：[GNU Affero General Public License v3.0](LICENSE.txt)
- 原始版权声明（Copyright (C) OpenAni and contributors）均予保留
