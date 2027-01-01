# 构建打包

如果遇到问题，请查看 [常见构建和运行问题](#常见构建和运行问题)。

## Android TV 构建与签名

每次推送和手动触发都会运行 [Android TV CI](../../.github/workflows/android-tv-ci.yml)。主分支默认构建并上传四份独立 ZIP（`armeabi-v7a`、`arm64-v8a`、`x86_64`、`universal`），使用 CI 测试签名与独立包名 `io.github.asukayaka.animated.tv.ci`。其他分支或手动取消 `build_release` 会得到 `animated-debug-*`，默认包名带 `.debug2`，使用运行器的调试签名。CI 包在应用内的「CI 测试版」通道里只接收主分支推送后成功运行的 `animated-release-*`。

CI、预发布和正式发布只构建 Android 6.0 兼容版，检查四个 APK 的签名、包名、版本、minSdk 23、ABI 和原生库依赖。

预发布和正式发布只在 Actions 里手动运行 [Animated Release](../../.github/workflows/release.yml)（`workflow_dispatch`）：选择 `prerelease` 并填 `X.Y.Z-beta.N`，或选择 `stable` 并填 `X.Y.Z`。版本必须高于同通道已发布版本，`stable` 不要求高于尚未发布的 beta。预发布创建 GitHub pre-release，不更新 `latest`；正式版更新 `latest`。发布工作流先跑主机回归测试，再构建Android 6 兼容包，共四个 APK。

| 用途 | Actions 配置 |
|---|---|
| 优化版 CI | Secrets 为 `ANDROID6_TEST_KEYSTORE_BASE64`、`ANDROID6_TEST_KEYSTORE_PASSWORD`、`ANDROID6_TEST_KEY_ALIAS`、`ANDROID6_TEST_KEY_PASSWORD`。变量 `ANDROID6_TEST_CERT_SHA256` 默认使用历史测试证书指纹 |
| 正式发布 | Secrets 为 `SIGNING_RELEASE_STOREFILE`（Base64）、`SIGNING_RELEASE_STOREPASSWORD`、`SIGNING_RELEASE_KEYALIAS`、`SIGNING_RELEASE_KEYPASSWORD`。变量 `SIGNING_RELEASE_CERT_SHA256` 填正式证书 SHA-256 指纹，必须区别于 CI 证书 |

正式版标签为 `v主.次.修订`。发布前先核对签名材料和用户迁移方案。正式版与 CI 都用 UTC 分钟数作为 Android versionCode，同一次发布的各架构共用一个值。校验通过后一次提交四个 APK，已发布的同名版本不可自动覆盖。请在隔离环境中备份签名文件，密码分开保存。切勿将这些内容写入仓库或日志。

发布流程把核对后的 versionCode 写入 Release 正文的 `<!-- animated-android-version-code: 数字 -->` 元数据。Android 更新同时比较语义版本与版本码：候选版本码小于当前 APK 时跳过，并继续寻找其他可安装候选；相同版本码允许覆盖。正式补丁可在较高系列 Beta 之后发布，较早构建的 Beta 不会推荐给已安装新补丁的用户。历史候选缺少或包含无效、重复元数据且没有其他可核对的更新时，界面提示无法核对版本码；不要根据上传时间猜测，只有核对原始 APK 清单后才能补填历史元数据。安装器启动前还会读取实际 APK 清单拒绝降级。此检查在安装包含该逻辑的客户端后生效。

**安装迁移**　v1.0.3 与历史 CI 使用同一张证书。Android 6 不支持用不同签名直接覆盖。切换到独立正式签名时，需先备份设置和个人数据，再卸载旧包、安装新包并重新登录。旧版普通设置备份不含登录凭据、代理、播放记录和下载文件。新版可勾选播放记录和订阅，手动导出的数据源可能含私人信息，请勿分享。当前 CI 测试包可并存，无法访问原包的数据。签名差异也会影响新系统，当前发布流程未配置签名轮换链。

**Android 6**　Actions 在 Linux 上使用 NDK r27c 构建 [API 23 兼容库](../../torrent/anitorrent/native/android6compat/README.md)，再用 `-Pani.android.legacy=true` 运行 Gradle。基础 AAR 由 Git 跟踪，兼容 AAR 由脚本生成。

发布说明和标签由[发布工作流](../releases/README.md)在测试和打包成功后生成。

## 从源码构建 Android TV 应用

准备 JDK 21、Android SDK Platform 37（`platforms;android-37.0`）和 Build Tools 36.0.0。首次构建需要联网下载 Gradle 和依赖。

```bash
git clone https://github.com/AsukaYaka/animated-waddle.git
cd animated-waddle
```

在仓库根目录的 `local.properties` 中设置 SDK 路径。更新仓库与文件名前缀已在 [gradle.properties](../../gradle.properties) 中配置。使用弹弹play 功能时，按[构建文档](#弹弹play)配置自己的应用凭据。

```properties
sdk.dir=/path/to/android-sdk
```

以 Android 6.0 的 32 位 ARM 电视为例，先在 Linux 上按[原生库说明](../../torrent/anitorrent/native/android6compat/README.md)准备 NDK、binutils 和 patchelf，再生成兼容库并构建 Debug APK。Actions 会自动执行这些步骤。

```bash
python3 torrent/anitorrent/native/android6compat/build.py --ndk "$ANDROID_HOME/ndk/27.2.12479018"
bash scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Pani.android.abis=armeabi-v7a
```

APK 输出到 `app/android/build/outputs/apk/defaultTv/debug/`。不指定架构时默认构建 `arm64-v8a`，要包含全部支持的架构请用 `-Pani.android.abis=all`。

## 客户端凭据与网络

Bangumi 登录使用 `BANGUMI_OAUTH_CLIENT_ID` 和 `BANGUMI_OAUTH_CLIENT_SECRET`，手机授权回跳另有可选的 `BANGUMI_OAUTH_RELAY_CLIENT_ID` 和 `BANGUMI_OAUTH_RELAY_CLIENT_SECRET`。现有回跳服务只转发浏览器授权结果，令牌交换和刷新在客户端完成。随 APK 分发的 OAuth 应用凭据、TMDB 令牌和弹弹play 配置均可被提取，应视为公开。请监控服务用量，遇到滥用时在对应开发者后台撤销并更新构建配置。需要保密的操作应在受控后端完成。

Android 更新只使用 GitHub API 提供的 SHA-256。正式 APK 可通过允许的 HTTPS 镜像下载。Actions 只直连 API 获取元数据和 ZIP 地址，跳转到临时存储时不带令牌。使用短期、单仓库、仅有 Actions 读取权限的 fine-grained token，或在浏览器登录 GitHub 手动下载。设备中保存的令牌位于应用私有数据目录，未使用硬件密钥加密。局域网控制台使用 HTTP，控制台地址和二维码具有操作权限。请仅在可信网络中使用，特别是提交凭据或迁移含登录状态的整机数据时。

## 弹弹play

本仓库的 Android TV CI 包和正式包默认启用[弹弹play 开放弹幕网络](https://doc.dandanplay.com/open/)，使用 Animated 已获授权的应用凭据（AppId `j5ygtqp2yg`，回调地址 `https://api.dandanplay.net/api/v2/oauth/callback/app/j5ygtqp2yg`）。Fork 需要确认自己获得了服务方授权，并使用自己的凭据；不要把真实凭据写进源码、日志和截图。

1. 在[开发者中心](https://dev.dandanplay.com/)为自己的项目提交申请，确认已获准使用相关接口。
2. 在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中，将同一应用的 `DANDANPLAY_APP_ID` 和 `DANDANPLAY_APP_SECRET` 保存为 Secrets，再将仓库变量 `DANDANPLAY_ENABLED` 设为 `true`。开启后，凭据缺失会使构建失败。关闭时，工作流不向构建脚本传递这两项凭据。
3. 运行 Android TV CI。在播放器里选择「弹幕 → 手动匹配」，搜索作品并选择一集，查看弹幕条数。

`scripts/dandanplay-ci.py` 使用系统 Python 3 和 `cryptography` 打包配置，检查每个 APK 的 DEX 是否包含对应配置和明文密钥。工作流在启用时用 `python3 -m pip install cryptography` 安装依赖。客户端在设备上签名，解密材料也随包分发，密钥仍可能被提取。自行构建可在被 Git 忽略的 `local.properties` 设置 `ani.dandanplay.app.id` 和 `ani.dandanplay.app.secret`。运行时的远程清单无法提供或覆盖弹弹play 凭据。

遇到 HTTP 403 和 `Invalid AppId` 时，先确认审核和启用状态，再核对 AppId 与密钥。客户端会暂停五分钟，避免多个匹配请求重复失败。轮换凭据后需重新打包。

## 打包 Android APP

默认只构建 `arm64-v8a`。如果你需要完整 APK 集合，可在 `local.properties` 中加入
`ani.android.abis=all`。

在 IDE 中双击 Ctrl，可用的命令：

- `bash scripts/gradle-lock.sh assembleRelease` - 编译发布版
- `bash scripts/gradle-lock.sh assembleDebug` - 编译测试版
- `bash scripts/gradle-lock.sh installRelease` - 构建发布版并安装到模拟器
- `bash scripts/gradle-lock.sh installDebug` - 构建测试版并安装到模拟器

在 IDE 上也可以选择 `Build -> Build Bundle(s) / APK(s) -> Build APK(s)` 来构建 APK。

### Baseline profile

`app/android/src/main/baseline-prof.txt` 列出我们自己代码里需要提前编译（AOT）的类，打包时与 Compose 等库自带的规则
一起合并进 APK（`assets/dexopt/baseline.prof`）。侧载安装的应用装完是未编译状态（`adb shell dumpsys package dexopt`
里是 `verify`），解释执行比编译后慢 3~5 倍；应用第一次启动时 `profileinstaller` 把这些规则交给系统，系统下一次后台编译
（设备空闲时的 bg-dexopt）就会编译整套启动、浏览和播放的代码，而不只是用户恰好用过的那部分。

规则按包和类写通配，日常改代码不需要重新生成。页面结构大改之后可以在真机上重新录制一次：

1. 在测试机上装 release 包，执行 `adb shell cmd package compile -m verify -f <包名>` 回到未编译状态。
   ART 只在解释执行时记录用到的方法，所以一定要先回到 `verify`。
2. 冷启动，把首页、详情页、新番时间表、搜索、播放页（包括换源）都走一遍。
3. 执行 `adb shell cmd package dump-profiles <包名>`，再 `adb pull /data/misc/profman/<包名>-primary.prof.txt`。
4. 执行 `uv run python scripts/baseline-profile/gen-rules.py <导出的记录> <测试机上装的那个 APK>`，脚本直接改写
   `baseline-prof.txt`。

生成规则时，一个包里用到过的字节码超过三成就整包收录，否则只收录用到过的类（连同内部类）；类名以 `Tv` 开头的 TV
界面全部收录。打包时通配规则先按混淆前的类名展开，R8 生成的合成类（`me.him188.ani.r8`）由 R8 按规则里的原方法自动带上。

验证：装包后冷启动一次（logcat 有 `ProfileInstaller: Installing profile`），`adb shell cmd package dump-profiles <包名>`
导出的记录里应当已经有没打开过的页面的类；`adb shell cmd package compile -m speed-profile -f <包名>` 可以模拟系统的后台编译。

## 打包 iOS APP

默认不启用 iOS 构建。打包之前，请先在 `local.properties` 中加入：

```properties
ani.enable.ios=true
ani.build.framework=true
```

然后运行以下命令初始化项目：

1. `bash scripts/gradle-lock.sh podInstall`。如果找不到 pod，可以自行 `cd app/ios && pod install`。
2. `bash scripts/gradle-lock.sh patchInfoPlist`

在 IDE 中双击 Ctrl，可用的命令：

- `bash scripts/gradle-lock.sh buildDebugIpa` - 构建测试版（安装需要自签）
- `bash scripts/gradle-lock.sh buildReleaseIpa` - 构建发布版（安装需要自签）

## 打包桌面应用

要构建桌面应用，请参考 [Compose for Desktop]
官方文档，或简单执行 `bash scripts/gradle-lock.sh createReleaseDistributable`
，结果保存在 `app/desktop/build/compose/binaries` 中。

一个操作系统只能构建对应的桌面应用，例如 Windows 只能构建 Windows 应用，而不能构建 macOS 应用。

## 运行测试版应用

参考[运行和调试 APP](running.md)。

## 运行测试

在 IDE 中双击 Ctrl，执行 `bash scripts/gradle-lock.sh check` 可以运行所有测试，包括单元测试和 UI 测试。

iOS 目标默认关闭，仅 macOS 支持。Actions 的测试范围见[测试说明](testing.md)。

> [!TIP]
> **重复运行测试**
>
> 由于启用了 Gradle build cache，如果代码没有修改，test 就不会执行。
>
> 可使用 `bash scripts/gradle-lock.sh clean check` 清空缓存并重新运行所有测试。

## 常见构建和运行问题

### 编译报错找不到 `Res.*`

这是 Compose 的 bug，请生成 Compose Multiplatform 资源：

执行 `bash scripts/gradle-lock.sh generateComposeResClass` 即可生成一个 `Res` 类，用于在 `:app:shared` 访问资源文件。

### Android 触发断点恢复运行后，APP 无响应

打开 `app.android` 的配置，将 Debugger -> Debug type 改为 Java only。

### 启动 PC 版时报错 `ClassNotDefFoundError`

打开 `Run Desktop` 的配置，复制一份，将 "Use classpath of module" 改为 `ani.app.desktop.test`。
如果又遇到了，则改回来 `ani.app.desktop.main`。
