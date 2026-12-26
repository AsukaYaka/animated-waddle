# 构建打包

如果遇到问题，请查看 [常见构建和运行问题](#常见构建和运行问题)。

## 弹弹play

Animated 通过[开放弹幕网络](https://doc.dandanplay.com/open/)的请求签名访问搜索、匹配、读取和应用弹幕发送接口。应用弹幕使用 `POST /api/v2/comment/{episodeId}/app`，额度由平台分配。这些调用不使用弹弹play 用户 OAuth，开发者中心可保留默认回调地址。Bangumi 登录单独配置。

自行打包时，请使用在[开发者中心](https://dev.dandanplay.com/)注册并获准用于自己项目的凭据。源码构建可省略这两项，仍可使用本地弹幕和自选服务器。

- Android TV 测试包与正式包使用仓库 **Settings → Secrets and variables → Actions → Secrets** 中的 `DANDANPLAY_APP_ID` 和 `DANDANPLAY_APP_SECRET`。应用密钥 1 或密钥 2 任选有效的一把。缺少任何一项时，工作流会在打包前报错。
- `scripts/dandanplay-ci.py` 用系统 Python 3 和 `cryptography` 生成本次构建的加密配置，并验证每个 APK 的 DEX 含有对应配置且没有明文应用密钥。应用在设备上签名，因此解密材料也随包分发，无法保证密钥不会被提取。不要把真实凭据写进源码、日志、Issue 或截图。
- 自行构建时可在被 Git 忽略的 `local.properties` 设置 `ani.dandanplay.app.id` 和 `ani.dandanplay.app.secret`，也可使用 `scripts/app-config.py` 管理的加密应用配置。CI 使用独立的内置配置，不依赖远程清单分支。

验证时，在播放器里选择「弹幕 → 手动匹配」，搜索作品并选择一集，查看弹幕条数。遇到 HTTP 403 和 `Invalid AppId` 时，先确认开发者中心的审核及启用状态，再核对 AppId 与密钥是否属于同一应用。遇到 `Invalid AppId` 时，客户端会暂停五分钟，避免各个匹配接口重复请求。凭据保持不变时，平台开通权限后可等五分钟再试，或重启应用。轮换凭据后需重新打包。

## 打包 Android APP

默认只构建 `arm64-v8a`。如果你需要完整 APK 集合，可在 `local.properties` 中加入
`ani.android.abis=all`。

在 IDE 中双击 Ctrl，可用的命令：

- `./gradlew assembleRelease` - 编译发布版
- `./gradlew assembleDebug` - 编译测试版
- `./gradlew installRelease` - 构建发布版并安装到模拟器
- `./gradlew installDebug` - 构建测试版并安装到模拟器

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

1. `./gradlew podInstall`。如果找不到 pod，可以自行 `cd app/ios && pod install`。
2. `./gradlew patchInfoPlist`

在 IDE 中双击 Ctrl，可用的命令：

- `./gradlew buildDebugIpa` - 构建测试版（安装需要自签）
- `./gradlew buildReleaseIpa` - 构建发布版（安装需要自签）

## 打包桌面应用

要构建桌面应用，请参考 [Compose for Desktop]
官方文档，或简单执行 `./gradlew createReleaseDistributable`
，结果保存在 `app/desktop/build/compose/binaries` 中。

一个操作系统只能构建对应的桌面应用，例如 Windows 只能构建 Windows 应用，而不能构建 macOS 应用。

## 运行测试版应用

参考[运行和调试 APP](running.md)。

## 运行测试

在 IDE 中双击 Ctrl，执行 `./gradlew check` 可以运行所有测试，包括单元测试和 UI 测试。

默认配置下，macOS 上不会包含 iOS 测试；如果启用了 iOS 目标，测试总数会到 11,000+。Windows 上只能运行安卓和
JVM 平台测试，无法运行 iOS 测试。

> [!TIP]
> **重复运行测试**
>
> 由于启用了 Gradle build cache，如果代码没有修改，test 就不会执行。
>
> 可使用 `./gradlew clean check` 清空缓存并重新运行所有测试。

## 常见构建和运行问题

### 编译报错找不到 `Res.*`

这是 Compose 的 bug，请生成 Compose Multiplatform 资源：

执行 `./gradlew generateComposeResClass` 即可生成一个 `Res` 类，用于在 `:app:shared` 访问资源文件。

### Android 触发断点恢复运行后，APP 无响应

打开 `app.android` 的配置，将 Debugger -> Debug type 改为 Java only。

### 启动 PC 版时报错 `ClassNotDefFoundError`

打开 `Run Desktop` 的配置，复制一份，将 "Use classpath of module" 改为 `ani.app.desktop.test`。
如果又遇到了，则改回来 `ani.app.desktop.main`。
