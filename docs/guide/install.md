# 安装

[← 返回首页](../../README.md) · [下载正式版](https://github.com/AsukaYaka/animated-waddle/releases/latest) · [安装排障](#装不上怎么办)

## 选择更新通道

| 通道 | 安装与更新 |
|---|---|
| [正式版](https://github.com/AsukaYaka/animated-waddle/releases/latest) | 日常使用。在「设置 → 软件更新」检查更新。 |
| [预发布版](https://github.com/AsukaYaka/animated-waddle/releases) | 在带 Pre-release 标记的版本中试用新功能。 |
| [Animated CI](https://github.com/AsukaYaka/animated-waddle/actions/workflows/android-tv-ci.yml) | 用于测试，和正式版或预发布版可以并存。打开成功的主分支构建，在 Artifacts 下载对应架构的 ZIP，解压后安装 APK。 |

从 1.0.4-beta.1 起，正式版和预发布版共用包名 `io.github.asukayaka.animated.tv` 和签名，可以覆盖升级并保留应用数据。目标包的版本码需要更高。例如从 1.0.4-beta.3 可直接升级到 1.0.4。正式版也可直接升级至下一版本的预发布包。切回正式版时，请等版本码更高的正式版。CI 包名以 `.ci` 结尾，数据独立。

## 从旧签名迁移

1.0.3 与使用旧签名的同包名测试版无法直接覆盖安装 1.0.4 或之后的版本。卸载会清除应用数据。

1. 在旧版导出设置，另存需要保留的个人数据和下载文件。普通设置备份不含登录凭据、代理、播放记录或下载文件。将备份保存在应用目录外。
2. 确认备份可用、重要数据已保存，再卸载旧版。如果还需要旧版数据，可以先保留旧版，安装独立包名的 Animated CI 试用。两者数据各自独立。
3. 安装新版，恢复设置并重新登录，核对订阅列表。

## 下载哪个包

Animated 从 1.0.6-beta.1 起仅提供 Android 6.0 及以上系统通用的 `legacy` 兼容包。需要常规包请前往[上游 Izuko TV](https://github.com/GrahamZen/izuko-tv/releases/latest)。两个应用单独安装，数据独立。

在发布页的 Assets 中按**系统架构**选择文件名带以下后缀的 APK。64 位芯片也可能运行 32 位系统。不确定时选通用包。

| 通用包 | 32 位 ARM | 64 位 ARM | x86_64 |
|:---|:---|:---|:---|
| `legacy-universal.apk` | `legacy-armeabi-v7a.apk` | `legacy-arm64-v8a.apk` | `legacy-x86_64.apk` |

Android 8.1 及以上系统的旧版 Animated 可能检查不到兼容包。使用 1.0.4 至 1.0.5 正式版或预发布版的用户可手动下载新版覆盖安装一次。1.0.3 及旧签名用户请先阅读迁移说明。

将 APK 通过 USB 或电视厂商的投送工具传到电视，再用文件管理器打开安装。手机和平板也可安装。个别盒子（如腾讯极光盒子 7S）拒装通用包时，选择与系统架构匹配的分包。首次打开可参考[使用指南](usage.md)。

Windows、macOS、Linux 和 iOS 请使用[上游 Animeko](https://github.com/open-ani/animeko)。

## 装不上怎么办

- **提示「解析软件包时出现问题」**　请确认系统为 Android 6.0 或以上，选用带 `legacy` 的 APK，检查下载文件和 U 盘是否完好。
- **提示「软件包与现有软件包存在冲突」或签名不一致**：电视上已经装了签名不同的 Animated（比如从第三方网站或市场下载的），请先按上面的迁移说明备份数据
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
