# 安装

[← 返回首页](../../README.md)

## 下载哪个包

- **第一次装**：在 [Releases](https://github.com/AsukaYaka/animated-waddle/releases/latest) 下载 Android TV APK，按电视的 Android 版本和系统架构选择安装包，再用电视的文件管理器打开 APK 安装。Android 6.0–8.0 使用文件名带 `legacy` 的兼容包，Android 8.1 及以上使用常规包；架构不确定时选择对应的 `universal`。也可以把 APK 下载到手机，再通过 USB 或电视厂商的投送工具传到电视。
- **更新**：有新版本时首页会提示，在「设置 → 软件更新」里可以直接更新；也可以在 [Releases](https://github.com/AsukaYaka/animated-waddle/releases/latest) 下载新版覆盖安装。
- **自己选安装包**：在 [Releases](https://github.com/AsukaYaka/animated-waddle/releases/latest) 下载 APK（手机、平板也能装）。默认下 `universal`（包含全部架构）；确切知道设备系统架构的，可以直接下对应的分架构包，体积更小。
- **装不上**：个别盒子会拒装 `universal`（如腾讯极光盒子 7S），这时改下 `armeabi-v7a`，还不行再试 `arm64-v8a`。设备信息里显示 64 位，不代表能装 64 位的包：不少电视和盒子的系统是 32 位的，装 `arm64-v8a` 会失败。
- **系统要求**：支持 Android 6.0（API 23）及以上的 Android TV。Android 6.0–8.0 使用 `legacy` 兼容包。Android 6、7 上应用退到后台后 BT 下载可能被系统停掉。

Windows、macOS、Linux 和 iOS 请使用[上游 Animeko](https://github.com/open-ani/animeko)。

## 装不上怎么办

- **提示「解析软件包时出现问题」**：多半是电视系统低于安装包的要求（常规包要 Android 8.1，`legacy` 兼容包要 6.0），或者文件没下完整、U 盘里的文件读不出来。确认 Android 6.0–8.0 使用 `legacy` APK，并重新下载文件
- **提示「软件包与现有软件包存在冲突」或签名不一致**：电视上已经装了签名不同的 Animated（比如从第三方网站或市场下载的），先卸载它再装。卸载会清掉本地数据
- **提示「软件包似乎无效」**：文件下坏了，重新下载 APK
- **安装界面装到一半就没了、没装上**：重启电视后再安装；仍然失败时尝试电视品牌自带的应用管理或安装功能
- **文件管理器里看不到安装包**：部分电视把 APK 藏起来了，康佳在文件管理里连按 5 次菜单键，飞利浦按隐藏键，海信 / Vidda 要先打开「商场模式」
- **系统拦下安装**：部分品牌只认自家的安装渠道或带黑名单：

  | 品牌 | 能走的路 |
  |---|---|
  | 小米 / Redmi | 手机「小米电视助手」推送，或 ADB 安装 |
  | TCL / 雷鸟 | 安装包拷到 U 盘根目录，在「电视卫士 → 极速安装」里装 |
  | 海信 / Vidda | 打开「商场模式」后用 U 盘装，或用手机「海信爱家」投送 |
  | 创维 / 酷开 | 只认「应用圈」，要在工厂模式里打开 ADB 安装 |
  | 华为 / 荣耀智慧屏 | HarmonyOS 4.3 及以前安装时选「信任」；HarmonyOS 5（MateTV）不能装 APK |
  | 长虹 / 乐视 / 运营商盒子 | 多数禁止第三方应用，只能 ADB 或刷机 |

- **反馈问题**：提供电视品牌和型号、Android 版本、APK 文件名，以及安装时显示的错误信息
