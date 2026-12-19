# animated

**animated**（原 [Izuko TV](https://github.com/GrahamZen/izuko-tv)）的 **Android 6.0（API 23）TV 兼容分支**。

本仓库的直接上游是 [GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv)，最终上游是
[open-ani/animeko](https://github.com/open-ani/animeko)。本仓库与 OpenAni、GrahamZen 均无隶属关系，
问题请反馈到本仓库，不要打扰上游。

项目使用 [GNU Affero General Public License v3.0](LICENSE.txt) 发布。相对上游的修改记录在提交历史和
[FORK.md](FORK.md) 中，完整源代码即本仓库。

---

## 当前状态

当前目标是把 animated 跑到 Android 6.0（API 23）的电视和电视盒子上。现已能通过 CI 生成
`minSdk 23` 的 TV debug APK，但这是**兼容性测试包**，不是完整可日常使用的发行版。

已经完成的兼容改动：

- `utils/ktor-client/.../PublicDns.kt`：DNS 兜底由 API 24+ 才有的 `CompletableFuture` 改为
  `CountDownLatch`，避免 Android 6 上 DNS 失败时闪退。
- `utils/io/.../Path.kt`：`kotlinx.io` 的 `atomicMove` 在没有 `java.nio.file` 的系统上抛异常时，
  回退为复制后删除；缓存迁移、缩略图缓存等同步处理。
- WebView：旧版 `shouldOverrideUrlLoading(WebView, String)` 回调已覆盖；API 26 的
  `onRenderProcessGone` 隔离到仅在 Android 8+ 加载的子类，避免 Android 6 类验证失败。
- 数据源订阅：`raw.githubusercontent.com` 地址优先走 jsDelivr 镜像，再回退 raw / GitHub 加速镜像。
- Bangumi 登录：构建时可通过 GitHub Actions secrets 注入 OAuth 客户端凭据；应用内授权页的回调拦截兼容
  Android 6 的旧版 WebView。
- 基础兼容：TLS 根证书注入、ONNX Runtime 固定 1.20.0、LocaleList 兼容；`java.util.Base64` 等
  API 24+ 调用替换为 API 23 可用实现，其余无法直接替换的调用依赖 D8 desugaring/backport。

最新一次 CI 构建已通过（`minSdk 23`），但**尚未在 Android 6 真机上完成完整功能验证**。
目前已知 BT/磁力播放仍不可用，详见下一节。

---

## Android 6 已知缺陷与限制

| 范围 | 现状 | 影响 / 说明 |
|---|---|---|
| 磁力 / BT 播放 | **不可用** | `libanitorrent.so`、`libtorrent-rasterbar.so` 按 API 24 目标构建，Android 6 缺少 `__pwrite_chk`、`__pread_chk`、`getifaddrs`、`if_nameindex`、`if_nametoindex` 等符号，加载时出现 `UnsatisfiedLinkError`。需要重编原生库或提供兼容符号层。 |
| 后台下载 / 保活 | 受限 | API 27 以下不使用独立的 torrent 服务进程，BT 引擎在应用进程内运行；退到后台后更容易被系统回收。 |
| ONNX Runtime | 锁定 1.20.0 | 1.21 起的 Android AAR `minSdk` 为 24。依赖新版本 ONNX 的图像增强/超分等能力受限。 |
| TLS / ECH | 部分覆盖 | Android 6 系统根证书库较旧，应用通过 `LegacyTrust` 为 Ktor、OkHttp、`HttpsURLConnection` 补充 ISRG Root X1/X2 等根证书；WebView 使用系统 WebView 自己的信任库，部分 Let's Encrypt 站点或 ECH 站点可能握手失败。 |
| WebView / 验证码 / 网页登录 | 存在风险 | Android 6 自带 WebView 版本可能很旧，现代页面、验证码、登录页或数据源网页可能显示异常或执行失败；WebView 渲染进程回调已做版本隔离，网页侧行为仍需真机验证。 |
| API 24+ 调用与 desugaring | 需持续检查 | legacy 构建启用了 `desugar_jdk_libs_nio`，`jvmMain` 里的 `java.nio.file` 等由 desugar 回填；`kotlinx.io` 移动失败时有回退。新增代码仍应使用 `Build.VERSION.SDK_INT` 判断或改用 API 23 可用实现，并以 lint `NewApi` 为准。 |
| Bangumi OAuth 登录 | 依赖构建配置 | 本地构建若未配置 `ani.bangumi.oauth.*`，电视端会提示“该构建未配置 Bangumi 登录凭据”；仍可通过 Web 控制台的个人令牌或账号密码路径登录。凭据不提交到仓库。 |
| 数据源订阅 | 依赖镜像 | 默认订阅优先走 jsDelivr，再回退 raw / GitHub 加速镜像；网络环境恶劣或镜像失效时会更新失败。部分数据源依赖 WebView、BT 或外部服务，Android 6 上可能不可用。 |
| 真机验证 | 不完整 | 当前 CI 只验证 debug 包编译和产物上传；安装、首次引导、播放、缓存、更新、安装助手、TMDB 图片等路径尚未在 Android 6 电视上逐项回归。 |
| 低端设备性能 | 待验证 | Android 6 电视盒子通常内存和 GPU 较弱，Compose 界面、首次启动和视频解码的实际流畅度需要真机测试。 |

---

## 长期目标

把 Android 6（API 23）从“能编译的 debug 兼容包”推进到**可持续维护的正式 legacy 目标**：

1. **恢复磁力 / BT 播放**：使用 Android NDK 按 API 23 重编 anitorrent / libtorrent 原生库，或提供稳定可用的兼容符号层，让边下边播和后台 BT 下载恢复。
2. **建立 Android 6 回归矩阵**：在真实 Android 6 电视/盒子和模拟器上，覆盖“安装 → 首次引导 → Bangumi 登录 → 订阅加载 → 在线播放 → 缓存 → Web 控制台 → 更新”的完整路径，并把结果接入 CI。
3. **清理 API 24+**：持续扫描并消除 API 24/25 才有的调用，减少 `tools:overrideLibrary` 的使用，把 lint `NewApi` 作为合并门禁。
4. **保持可 rebase**：Android 6 改动尽量集中在小范围钩子或独立模块，定期与 [GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv) 和 [open-ani/animeko](https://github.com/open-ani/animeko) 对齐，并把差异写进 [FORK.md](FORK.md)。
5. **提供正式 legacy 发行包**：完成 release 签名、安装助手、自动更新选包规则和 release 说明，让 Android 6 用户不用手工拼 debug APK。

---

## 构建方法

### 环境要求

- JDK 21
- Android SDK：`compileSdk 37`、`build-tools 36.0.0`、`platform-tools`
- Git，以及可用的 Android SDK licenses
- 当前构建使用仓库内预编译原生库（`torrent/anitorrent/native/repo`），常规 TV debug 构建不要求本地 NDK
- 仓库使用 Gradle Wrapper（`./gradlew`），首次构建需要能访问 Maven / Google / JetBrains 仓库；CI 配置了华为云、腾讯云镜像和重试

### 1. 克隆与子模块

```bash
git clone https://github.com/AsukaYaka/animated-waddle.git
cd animated-waddle
git submodule update --init --recursive
```

### 2. 配置 `local.properties`

`local.properties` 已被 `.gitignore` 忽略，不要提交。示例：

```properties
sdk.dir=/path/to/android-sdk
ani.android.abis=all
ani.enable.firebase=false
kotlin.native.ignoreDisabledTargets=true
jvm.toolchain.version=21
jvm.toolchain.vendor=Eclipse Adoptium
ani.update.repository=AsukaYaka/animated-waddle

# 可选：Bangumi OAuth 客户端。留空时登录页会提示该构建未配置凭据。
ani.bangumi.oauth.client.id=
ani.bangumi.oauth.client.secret=
ani.bangumi.oauth.relay.client.id=
ani.bangumi.oauth.relay.client.secret=
```

如果只需要单 ABI，可把 `ani.android.abis` 改成 `arm64-v8a` 或 `armeabi-v7a`。

### 3. 构建 TV debug 兼容包

在多个会话共用同一个工作目录时，优先使用仓库自带的 Gradle 串行锁：

```bash
./scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Dorg.gradle.jvmargs=-Xmx8g
```

只有单个构建任务时，也可以直接运行：

```bash
./gradlew :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Dorg.gradle.jvmargs=-Xmx8g
```

`-Pani.android.legacy=true` 会把 Android 模块的 `minSdk` 降到 23，并开启 core library desugaring；
正式包的构建配置不受影响。

产物位置：

```text
app/android/build/outputs/apk/defaultTv/debug/android-default-tv-<abi>-debug.apk
```

默认 TV debug 包名是 `io.github.grahamzen.anime.tv.debug2`，`versionName` 带 `-tv` 后缀。

### 4. 使用 CI 脚本本地构建

`scripts/android6-ci.sh` 会自动写入 `local.properties` 并重试瞬态的 Gradle 失败。运行前设置：

```bash
export ANDROID_HOME=/path/to/android-sdk
export BANGUMI_OAUTH_CLIENT_ID=...
export BANGUMI_OAUTH_CLIENT_SECRET=...
export BANGUMI_OAUTH_RELAY_CLIENT_ID=...
export BANGUMI_OAUTH_RELAY_CLIENT_SECRET=...
bash scripts/android6-ci.sh
```

没有 OAuth secrets 时，可以把四个变量留空；编译仍会完成，只是 Bangumi 登录入口显示未配置。

### 5. GitHub Actions

仓库包含 `.github/workflows/android6-test2.yml`（`Android 6 Test`），通过 `workflow_dispatch` 手动触发：

- 构建任务：`bash scripts/android6-ci.sh`
- 产物：`app/android/build/outputs/apk/defaultTv/debug/*.apk`
- artifact 名称：`izuko-android6-debug-apks`，保留 14 天
- 需要的 Actions secrets：`BANGUMI_OAUTH_CLIENT_ID`、`BANGUMI_OAUTH_CLIENT_SECRET`、
  `BANGUMI_OAUTH_RELAY_CLIENT_ID`、`BANGUMI_OAUTH_RELAY_CLIENT_SECRET`，以及固定测试签名
  `ANDROID6_TEST_KEYSTORE_BASE64`、`ANDROID6_TEST_KEYSTORE_PASSWORD`、`ANDROID6_TEST_KEY_ALIAS`、
  `ANDROID6_TEST_KEY_PASSWORD`（未配置时退回 Android 默认 debug 签名，不同构建的证书会变）

每次构建的版本号随 run 变化：

- `versionName = 1.0.1-alpha<UTC yyyyMMdd>.<GITHUB_RUN_ID 补零 12 位>`，如 `1.0.1-alpha20261219.050489726917`
- `versionCode = UTC 纪元分钟数`（单调递增，覆盖安装不会被系统当成降级）

构建成功后 `scripts/android6-publish-release.sh` 会把 legacy 包发布到 tag `v<versionName>` 的 GitHub Release
（`prerelease=true`、不设为 latest），资产名 `izuko-<versionName>-legacy-<abi>.apk` 与同名 `.sha1`，
与应用内更新的资产选择规则一致。debug 测试版在设置里检查更新即可通过 GitHub API / jsDelivr / ghfast 及
`github-download-mirrors.json` 的下载镜像（电视上实测 `gh-proxy.org`、`gh-proxy.com` 可用）下载并安装；
正式版 stable 通道会忽略此测试 tag，不会提示安装 Android 6 专用测试包。

旧版 `.github/workflows/android6-test.yml` 是早期测试流程，现在也带相同的版本号与发布步骤，正式构建以 `android6-test2.yml` 为准。

---

## 关键文件

| 路径 | 作用 |
|---|---|
| `utils/ktor-client/.../PublicDns.kt` | 公共 DNS 兜底，`CountDownLatch` 版本 |
| `utils/io/.../Path.kt` | `SystemPath.moveTo` 的 Android 6 回退 |
| `app/shared/app-data/.../RepoHostedList.kt` | GitHub 文件镜像顺序（jsDelivr 优先） |
| `app/shared/application/.../CommonKoinModule.kt` | 订阅更新器的镜像选择 |
| `app/shared/app-data/androidMain/.../WebViewCaptchaBrowser.kt` | WebView 验证码 / 登录浏览器兼容 |
| `app/shared/app-data/androidMain/.../AndroidWebMediaResolver.kt` | WebView 视频资源解析兼容 |
| `scripts/android6-ci.sh` | CI / 本地 Android 6 TV 构建脚本 |
| `FORK.md` | 与上游 Izuko / Animeko 的全部差异说明 |
| `AGENTS.md` | 仓库开发约定、构建锁和验证工具说明 |

---

## 上游与许可证

- 本项目上游：[GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv)
- 最终上游：[open-ani/animeko](https://github.com/open-ani/animeko)
- 许可证：[GNU Affero General Public License v3.0](LICENSE.txt)
- 原始版权声明（Copyright (C) OpenAni and contributors）均予保留
- 本项目与 OpenAni、GrahamZen 没有隶属关系，也未获其认可；请在本仓库反馈 Android 6 兼容问题
