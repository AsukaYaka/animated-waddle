# 测试

本文说明如何编写和运行自动化测试。如需运行和调试 APP，请参考[运行和调试 APP](running.md)。

Web 控制台的浏览器模拟回归使用 Node.js 24 和 jsdom 26.1.0，直接执行 `RemoteControlPage.kt` 中的脚本。
运行 `npm install --prefix /tmp/animated-console-tests --ignore-scripts jsdom@26.1.0`，再运行
`NODE_PATH=/tmp/animated-console-tests/node_modules node --test scripts/test_*.cjs`。
用例覆盖手势取消、请求乱序、缓存勾选、业务失败重试和评分草稿；不连接真实电视或 Bangumi，不构建应用。
Android TV 回归工作流同时执行这些用例，并在 GitHub Actions 上执行 SQLite 迁移完整性测试。

## 单元测试

测试数量取决于平台、启用的目标和任务过滤条件。

主分支 CI 和正式发布共用 [Android TV 回归测试](../../.github/workflows/android-tv-tests.yml)。它在 Linux 上运行 Android 主机测试，选中的模块和测试类见 [android-tv-tests.py](../../scripts/android-tv-tests.py)。脚本核对 JUnit XML，指定的每个测试类至少要有一项通过，任务本身也必须成功。构建任务另行核对 APK 数量、包名、签名证书、版本名、版本码、最低 SDK、原生库架构和兼容包的原生库依赖。

设置 ANDROID_HOME 后，运行 python3 scripts/test_verify_tv_apks.py -v 可单独测试 APK 校验脚本。测试用临时证书签署最小 APK，检查包名、签名、版本、最低 SDK、包数量和架构目录，无需发布凭据或 Gradle。原生库依赖由构建任务在实际产物上检查。

CI 覆盖文件替换、播放失败恢复、更新选包与校验、配对与备份、换机限制、简繁转换、订阅和弹幕等。它没有启动模拟器或真机。BT 动态加载、局域网遥控、焦点和覆盖安装还需要设备验证。
我们建议你为所有新功能编写测试，不仅是为了验证功能的正确性，也是为了防止未来出现回溯问题。

### 测试源集结构

基于[多平台架构](kmp.md)，Ani 也拥有多平台测试。测试源集结构如下：

- `commonTest`
    - `jvmTest`
        - `desktopTest`
        - `androidDeviceTest`
    - `nativeTest`
        - `appleTest`
            - `iosTest`
                - `iosSimulatorArm64Test`
    - `skikoTest` (由 `desktopTest` 和 `iosTest` 共享)
- `androidHostTest`（KMP 库的主机测试也会编入共享的 `commonTest` 和 `jvmTest`）

提示：

- 绝大部分测试可写在 `commonTest` 里，它们会被所有平台共享，也就是所有平台都会执行这些测试；
- 对于桌面端专用的测试，应当放置在 `jvmTest` 或 `desktopTest`。
- 对于 iOS 专用的测试，应当放置在
  `nativeTest` 或 `appleTest` 或 `iosTest`。对于不依赖 Apple API 的部分，建议放置于 `nativeTest`；对于依赖
  macOS 和 iOS 都存在的 Apple API 的部分，建议放置于 `appleTest`；对于只能在 iOS 运行的部分，放置于
  `iosTest`。
- 如果是桌面端和安卓都可以使用的测试，则放置在 `jvmTest` 中。

### Android Instrumented Test

[Android Instrumented Test]: https://developer.android.com/training/testing/unit-testing/instrumented-unit-tests

项目拥有 [Android Instrumented Test]。安卓平台测试有以下两种：

- `androidHostTest`：使用本地 JDK 运行的单元测试，无法调用 Android SDK API
- `androidDeviceTest`：连接到安卓模拟器或真机运行

> [!TIP]
> **为什么要有两种测试?**
>
> 因为安卓 SDK 和 JDK 有些许区别。例如:
>
> - 安卓的 Regex 需要比 JDK 更多的转义。当不成对时，`\]` 在 JDK 可以去除前面的 `\`，而在安卓不可以。
    IDE 会提示去除 `\`，导致在安卓真机运行时才能发现问题 (而现在开发者更倾向于方便地用 PC
    缩小窗口大小来"模拟"安卓，很可能会漏掉 bug)
> - 部分 API 在安卓上没有，但在 `jvmMain` 内可以访问，导致运行时 `NoSuchMethodError`。例如
    `List.removeFirst()`

#### 如何在本地运行 instrumented test

1. 在 local.properties 增加 `android.min.sdk=30`
   > 因为 SDK 30 才支持函数名写空格 (我们已经有一万个 case 了，没办法回头改每个 case 的名字了)。
   > 反引号测试名只能使用英文字母、数字、空格、`-` 和 `_` (dex 类名不允许其他字符，D8 会直接拒绝)。
2. ADB 连接手机或者启动模拟器
3. `bash scripts/gradle-lock.sh connectedCheck`

说明：

- `bash scripts/gradle-lock.sh check` 不会执行 `androidDeviceTest` (但会执行 `androidHostTest` 和其他)。需要使用
  `bash scripts/gradle-lock.sh connectedCheck` 才能执行 instrumented test。默认会连接到 ADB 连接的一个设备，
  也就是需要提前插上手机或启动模拟器；
- IDE 内不支持从一个函数运行，只能用 `bash scripts/gradle-lock.sh connectedCheck` 运行全部；
- 这可能需要 5-10 分钟。

#### 我需要在日常提交代码前运行 instrumented test 吗？

不需要。绝大部分情况下不会有代码通过了 `commonTest` (即所有平台的 unit 测试)，但不能在安卓真机上运行。
本仓库的 Actions 只运行选定的主机测试。修改平台 API、设备交互或原生库加载时，应在相应 Android 版本上复核。

简单来说，日常仍然只需要测试 `bash scripts/gradle-lock.sh check` 通过后，即可 push commit 和提交 PR。

## UI 单元测试

在 `commonTest` 中可以编写 UI 测试。UI 测试使用 Compose Multiplatform 的测试框架，可以在所有平台运行。API
非常类似 Jetpack Compose 的测试框架。

示例：[me.him188.ani.app.ui.foundation.layout.CarouselAutoAdvanceEffectTest](https://github.com/open-ani/animeko/blob/e87c190fbe7078cfe461ae4176017174608e64bf/app/shared/ui-foundation/src/commonTest/kotlin/ui/foundation/layout/CarouselAutoAdvanceEffectTest.kt#L45)
