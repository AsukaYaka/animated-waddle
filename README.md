<div align="center">

# 🍿 Animated

### 把番剧海报墙搬上电视，拿起遥控器就能逛、就能看。

**适配Android 6.0 及以上的Izuko TV 动漫客户端** · Animated

[立即下载](https://github.com/AsukaYaka/animated-waddle/releases/latest) ·
[界面预览](docs/guide/screenshots.md) ·
[使用指南](docs/guide/usage.md) ·
[常见问题](docs/guide/faq.md)

[![Latest Release](https://img.shields.io/github/v/release/AsukaYaka/animated-waddle?display_name=tag&style=flat-square&color=7c3aed)](https://github.com/AsukaYaka/animated-waddle/releases/latest)
[![Android](https://img.shields.io/badge/Android_TV-6.0%2B-3ddc84?logo=android&logoColor=white&style=flat-square)](docs/guide/install.md)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue?style=flat-square)](LICENSE.txt)

</div>

## 认识 Animated

Animated 是基于 [Izuko TV](https://github.com/GrahamZen/izuko-tv) 构建的动漫播放客户端，面向 **Android 6.0（API 23）及以上设备**。它把搜索、收藏、播放和日常管理都围绕电视与遥控器设计；手机还能扫码打开 Web 控制台，打字、登录和管理数据源更轻松。

海报与条目信息来自 [Bangumi](https://bgm.tv/)，视频则由你配置或选择的数据源提供。Animated **不存储、不提供视频资源**。

<div align="center">

| 🧭 逛番与发现 | 🎞️ 播放与弹幕 | 📱 手机小帮手 |
|:---:|:---:|:---:|
| 搜索、分类、看新番时间表，发现下一部想看的作品 | 聚合在线源、网盘、WebDAV 与本地媒体；弹幕一起热闹 | 扫码打开 Web 控制台，搜索、控制播放、管理设置 |

</div>

## 看看长什么样

| 海报墙：按遥控器方向键自在浏览 | 播放器：常用操作都在手边 |
|:---:|:---:|
| <img src=".readme/images/features/tv-explore-hero.png" alt="Animated 电视端的探索页与海报墙" width="440" /> | <img src="docs/guide/images/remote-player.svg" alt="Animated 播放器的遥控器操作说明" width="440" /> |

更多探索、追番、搜索、详情页和 Web 控制台画面见[完整界面预览](docs/guide/screenshots.md)。

## 好用的小地方

- **遥控器优先**：从海报墙到播放器，方向键、确认键和返回键串起常用操作；海报可以先看简介，也能设置为直接播放或打开详情。
- **追番跟着 Bangumi 走**：浏览条目、管理收藏、同步观看进度；电视登录不方便时，拿手机扫二维码。
- **播放来源自己选**：可用在线数据源、网盘、WebDAV、本地文件夹，以及 Jellyfin / Emby 媒体库。BT / 磁力播放取决于设备与系统版本。
- **弹幕不冷场**：播放时匹配弹幕，也可以发送弹幕；来源是[弹弹play](https://www.dandanplay.com/)。
- **电视之外也能帮忙**：扫码打开手机 Web 控制台，方便输入文字、控制播放、管理缓存、登录和配置数据源。
- **坐下来就接着看**：支持离线缓存、继续观看、应用内更新，以及主屏幕频道和屏保。

## 安装

到 [最新 Release](https://github.com/AsukaYaka/animated-waddle/releases/latest) 下载 APK，用电视文件管理器打开安装。挑包时记住这几件事：

| 电视系统 | 安装包建议 |
|:---|:---|
| Android 6.0–8.0 | 下载文件名带 `legacy` 的兼容 APK；架构不确定时选择 `legacy-universal` |
| Android 8.1 及以上 | 下载常规 APK；架构不确定时选择 `universal` |

更新时可以在应用的「设置 → 软件更新」里检查，也可以从 Releases 下载新版覆盖安装。分架构 APK 体积更小；电视系统是 32 位时，即使硬件是 64 位，也要选择兼容的包。 

## 开始使用

👉 **第一次安装？** [完整安装指南与品牌排障](docs/guide/install.md)

1. 打开应用，用遥控器在探索、搜索和新番时间表里挑选作品。
2. 登录 Bangumi，同步收藏和观看进度；或者先逛逛再登录。
3. 在播放器里选可用来源。想添加数据源、输入文字或管理缓存时，长按返回键打开动作面板，再扫二维码进入手机 Web 控制台。

按键操作可以在[使用说明](docs/guide/usage.md)查看，常见连接和播放问题见[FAQ](docs/guide/faq.md)。

## 兼容性说明

- 支持 Android 6.0（API 23）及以上 Android TV。Android 6.0–8.0 使用 `legacy` 兼容 APK。
- Android 6 上 BT / 磁力已通过补系统符号兼容层（`getifaddrs` / `freeifaddrs` / `__pwrite_chk`）适配；若个别设备原生库仍无法加载，会自动跳过 BT 源而不影响在线源、网盘等其他功能。
- Android 6 / 7 设备上的 BT 引擎在应用退到后台后更容易被系统回收。
- 本项目是电视端客户端。与 Animeko 服务端绑定的弹幕池、一起看和跨设备播放进度同步等功能不提供；详见[与 Animeko 的区别](docs/guide/faq.md)。

## 从源码构建

需要 **JDK 21** 和 Android SDK（`compileSdk 37`、`build-tools 36.0.0`）。项目使用 Gradle Wrapper，首次构建需要访问 Maven、Google 与 JetBrains 仓库。

```bash
git clone https://github.com/AsukaYaka/animated-waddle.git
cd animated-waddle
```

在 `local.properties` 中设置 Android SDK 路径及应用内更新仓库：

```properties
sdk.dir=/path/to/android-sdk
ani.repository=AsukaYaka/animated-waddle
ani.update.repository=AsukaYaka/animated-waddle
ani.update.asset.prefix=animated
```

构建 Android TV debug 包：

```bash
./scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Dorg.gradle.jvmargs=-Xmx8g
```

APK 位于 `app/android/build/outputs/apk/defaultTv/debug/`。本地 CI 脚本为 `bash scripts/android-tv-ci.sh`；GitHub Actions 测试构建会上传按 ABI 分开的 artifact（每个 artifact 内含一个 APK），正式 Release 由 `v主版本.次版本.修订号` 标签触发，Release 更新日志由 `scripts/generate-release-notes.py` 自动生成（可在 `docs/releases/<tag>.md` 放精修说明）。

## 问题反馈

在本仓库 [Issues](https://github.com/AsukaYaka/animated-waddle/issues) 提交问题或建议，请勿提交到上游 Animeko。完整提交流程、模板选择与首批建议清单见[《Issue 提交方案》](docs/issue-plan.md)。

## 关于这个仓库

本仓库由 [GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv) 延续而来，最终上游是 [open-ani/animeko](https://github.com/open-ani/animeko)。Animated 与 OpenAni、GrahamZen 均无隶属关系；项目问题请在本仓库反馈。

我会尽力避免违反开源许可证或侵犯他人权利。如果发现本项目存在此类问题，请立即在本仓库提交 Issue。我们会尽快改正，并严厉批评我们的 AI 系统。

项目按 [GNU Affero General Public License v3.0](LICENSE.txt) 发布。完整源代码即本仓库，原始版权声明均予保留。

✨ 如果 Animated 让电视上的追番体验更顺手，欢迎点亮 ⭐，也欢迎通过 Issue 分享建议。
