# 构建打包

如果遇到问题，请查看 [常见构建和运行问题](#常见构建和运行问题)。

## 弹弹play

Android TV 的 CI 包和正式包默认关闭[弹弹play 开放弹幕网络](https://doc.dandanplay.com/open/)。本地导入和自选弹幕服务器可独立使用。应用凭据按项目签发，Fork 需要确认自己获得了服务方授权。不要使用上游的凭据或将真实凭据写进源码、日志和截图。

1. 在[开发者中心](https://dev.dandanplay.com/)为自己的项目提交申请，确认已获准使用相关接口。
2. 在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中，将同一应用的 `DANDANPLAY_APP_ID` 和 `DANDANPLAY_APP_SECRET` 保存为 Secrets，再将仓库变量 `DANDANPLAY_ENABLED` 设为 `true`。开启后，凭据缺失会使构建失败。关闭时，工作流不向构建脚本传递这两项凭据。
3. 运行 Android TV CI。在播放器里选择「弹幕 → 手动匹配」，搜索作品并选择一集，查看弹幕条数。

`scripts/dandanplay-ci.py` 使用系统 Python 3 和 `cryptography` 打包配置，检查每个 APK 的 DEX 是否包含对应配置和明文密钥。客户端在设备上签名，解密材料也随包分发，密钥仍可能被提取。自行构建可在被 Git 忽略的 `local.properties` 设置 `ani.dandanplay.app.id` 和 `ani.dandanplay.app.secret`。运行时的远程清单无法提供或覆盖弹弹play 凭据。

遇到 HTTP 403 和 `Invalid AppId` 时，先确认审核和启用状态，再核对 AppId 与密钥。客户端会暂停五分钟，避免多个匹配请求重复失败。轮换凭据后需重新打包。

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
