<div align="center">

# 🍿 Animated

### 在 Android 6.0 及以上的电视和盒子上追番

用遥控器逛海报墙，在手机上管理订阅。手机和平板也可以直接播放。

[**下载 APK**](https://github.com/AsukaYaka/animated-waddle/releases/latest) ·
[怎么选安装包](#安装) ·
[数据源和弹幕](#数据源和弹幕) ·
[界面预览](#界面预览) ·
[使用指南](docs/guide/usage.md) ·
[常见问题](docs/guide/faq.md)

[![最新版本](https://img.shields.io/github/v/release/AsukaYaka/animated-waddle?display_name=tag&style=flat-square&color=7c3aed)](https://github.com/AsukaYaka/animated-waddle/releases/latest)
[![Android TV 6.0+](https://img.shields.io/badge/Android_TV-6.0%2B-3ddc84?logo=android&logoColor=white&style=flat-square)](docs/guide/install.md)
[![AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue?style=flat-square)](LICENSE.txt)
[![MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red?style=flat-square)](LICENSE)

</div>

> [!NOTE]
> Animated 是 [Izuko TV](https://github.com/GrahamZen/izuko-tv) 的第三方修改版，项目源自 [Animeko](https://github.com/open-ani/animeko)。上游代码及衍生部分按 [AGPL-3.0](LICENSE.txt) 发布；独立辅助脚本中标有 [MITNC-1.1](LICENSE) 的文件按该许可使用，详见[许可范围](docs/contributing/license-map.md)。项目独立维护，与 GrahamZen、OpenAni 均无隶属关系，也未获其背书。使用中遇到问题，请在[本仓库反馈](https://github.com/AsukaYaka/animated-waddle/issues)。
>
> 海报与条目信息来自 [Bangumi](https://bgm.tv/)。视频由你选择或配置的数据源提供，Animated 不托管或分发视频资源。

| 🧭 发现与追番 | 🎞️ 选源与播放 | 📱 手机遥控 |
|:---:|:---:|:---:|
| 逛海报墙、查新番时间表，登录 Bangumi 同步收藏和看过的集数 | 切换在线源、网盘、WebDAV 或本地媒体，播放时可导入弹幕 | 扫码打开 Web 控制台，用手机打字搜索、控制播放、管理订阅和缓存 |

## 这个版本维护了什么

Animated 重点适配仍在使用 Android 6.0 的电视和盒子。兼容包支持 API 23，针对老系统修复了繁简转换导致的选源卡住、BT 原生库加载失败和播放器有声无画面等问题。具体改动见 [1.0.3 更新记录](docs/releases/v1.0.3.md)。

正式版与预发布版共用包名 `io.github.asukayaka.animated.tv` 和独立正式签名，更新来自本仓库。预发布版用于提前验证修复，版本号形如 `1.0.4-beta.1`；CI 测试包使用独立包名 `io.github.asukayaka.animated.tv.ci`，可与正式版同时安装。CI 在每次推送后自动构建，预发布与正式发布只能在 Actions 里手动触发。从 Actions 下载时，打开成功的运行记录，在 **Artifacts** 里选对应架构，解压 ZIP 后安装 APK。请先阅读[构建、签名与安装迁移说明](docs/contributing/building.md#android-tv-构建与签名)。
电视播放反复缓冲时，先选择码率较低的资源。播放器会在连续卡顿后逐步多攒一些数据，但网络持续低于视频码率时，增加缓冲只能延后下一次卡顿。

## 安装

> [!WARNING]
> 1.0.3 和旧版同包名 CI 使用历史签名，无法直接覆盖安装 1.0.4 Beta。卸载会清除本地数据，请先阅读[迁移说明](docs/guide/install.md#从旧签名迁移)，确认备份可用。

在[最新版本的 Assets](https://github.com/AsukaYaka/animated-waddle/releases/latest) 中，先按 Android 版本选一行，再按**系统架构**选一列。下表列出 APK 文件名的末尾部分。

| Android 版本 | 32 位 ARM（ARMv7） | 64 位 ARM（ARMv8） | 不确定架构 |
|:---|:---|:---|:---|
| 6.0–8.0 | `legacy-armeabi-v7a.apk` | `legacy-arm64-v8a.apk` | `legacy-universal.apk` |
| 8.1 及以上 | `armeabi-v7a.apk` | `arm64-v8a.apk` | `universal.apk` |

**例如，Android 6.0 的 32 位电视选 `legacy-armeabi-v7a.apk`。** 有些电视用的是 64 位芯片，运行的却是 32 位系统。Android 8.1 及以上选文件名中不带 `legacy` 的包。x86_64 设备也按相同规则选择对应版本。

把 APK 传到电视，用文件管理器打开安装。以后可在「设置 → 软件更新」检查更新。遇到解析失败、找不到 APK 等问题，请看[安装指南与品牌排障](docs/guide/install.md)。

## 第一次使用

1. **挑一部番。** 用方向键选中海报，按一次确定看简介，再按一次进入详情页。登录 Bangumi 后可以同步收藏和观看进度，也可以先用本地用户浏览。
2. **选一集播放。** 在播放器里按 ↑ 打开选源，按确定键暂停或继续。需要切换来源时，再按 ↑ 即可。
3. **用手机管理电视。** 手机和电视连到同一局域网，在播放器以外长按返回键或播放键，扫快捷操作面板右上角的二维码。手机用浏览器就能打开 Web 控制台，无需另装应用。

## 数据源和弹幕

### 为什么只有几个源？

在 Web 控制台里，「数据源 → 订阅」显示订阅文件里的条目总数，「数据源 → 列表」显示电视保存的源。播放器只显示当前剧集搜到的候选。

- **默认补充源**　新装或升级会添加 [Animated-subs](https://raw.githubusercontent.com/AsukaYaka/Animated-subs/dist/v1/animated.json)。已有订阅保持原样，手动删除后不会反复添加。已订阅完整 ani-subs 时，两份列表可能重叠。
- **次元城动画**　在「数据源 → 订阅」单独添加 `https://raw.githubusercontent.com/AsukaYaka/Animated-subs/dist/v1/cycani.json`。支持搜索和第一条线路的前 100 集。随后打开「设置 → 数据源管理 → 次元城登录」，在官网勾选「保持登录」。应用在新窗口确认个人主页可访问后才允许搜索和播放，手动停用过的源仍需自行打开。登录失效时自动暂停，网络异常时可重试。电视上的各个用户共享系统 WebView 中的站点登录，请只在可信设备上操作。旧版 WebView 可能无法加载官网。
- **想添加更多 CSS 源**　在「数据源 → 订阅」粘贴你信任的订阅地址，点「添加」。例如 [ani-subs](https://github.com/creamycake-anime/ani-subs) 的 `https://sub.creamycake.org/v1/css1.json`。这份订阅需要手动添加，升级会保留已有订阅。
- **Android 6 上更新成功，列表却缺项**　1.0.3 读取较大的订阅存档时可能误判文件损坏并重置列表。使用包含[存档修复](https://github.com/AsukaYaka/animated-waddle/commit/574ec81070d896d1765082d539987d62e714bf86)的新版，恢复或添加订阅后点「立即更新」。独立的 Animated CI 无法读取 1.0.3 的数据。
- **播放中刚更新过订阅**　在 Web 控制台的播放器里点「重新搜索（含新数据源）」，或退出播放页重新进入。

关于手机配对和换机，请看[常见问题](docs/guide/faq.md)。

### 怎么看弹幕？

在 Web 控制台的「播放器 → 弹幕」导入本地 XML 或 JSON 文件，或在「设置 → 播放与弹幕」添加可信的兼容服务器。匹配弹幕时，服务器会收到番名和集数。

本仓库的构建默认启用[弹弹play 官方接口](https://doc.dandanplay.com/open/)，使用 Animated 自己的应用凭据。也可以在播放器的弹幕源里关闭它，或改用本地导入与自建兼容服务器。应用凭据随包分发，仅用于按需搜索作品、匹配分集和读取弹幕，不提供 API 转发或镜像。

## 界面预览

| <img src=".readme/images/features/tv-explore-hero.png" alt="电视探索页的热门动画轮播与推荐" width="380"/> | <img src=".readme/images/features/tv-explore-more.png" alt="电视探索页的相似作品推荐" width="380"/> |
|:---:|:---:|
| 探索页展示热门动画和推荐 | 在「因为你喜欢」一行末尾按确定，查看更多相似作品 |
| <img src=".readme/images/features/tv-details.png" alt="作品详情页的评分、标签和收藏人数" width="380"/> | <img src=".readme/images/features/tv-details-episodes.png" alt="剧集列表与单集简介" width="380"/> |
| 查看评分、标签和收藏人数 | 长按分集剧照，阅读完整的单集简介 |
| <img src=".readme/images/features/tv-poster-wall.png" alt="电视海报墙" width="380"/> | <img src=".readme/images/features/tv-web-console.png" alt="电视上显示的 Web 控制台扫码入口" width="380"/> |
| 按观看距离调整海报大小 | 手机扫码打开 Web 控制台 |
| <img src=".readme/images/features/tablet-explore.png" alt="平板触屏探索页" width="380"/> | <img src=".readme/images/features/tablet-player-comments.png" alt="平板分栏播放和评论" width="380"/> |
| 平板上滑动浏览推荐 | 左边看视频，右边看单集评论 |

[更多界面预览](docs/guide/screenshots.md) · [播放器演示视频](https://github.com/user-attachments/assets/7f9fe051-a904-4157-a317-b13284390fec)

## 遥控器操作

播放时按 ↓ 显示进度条，按 ← / → 快退或快进，长按确定键临时倍速播放，松开恢复。

<img src="docs/guide/images/remote-player.svg" alt="播放器按键图解。上键打开选源，下键显示控制栏，确定键暂停或继续，长按默认 2.5 倍速。左右键每次跳转 5 秒，长按预览后按确定跳转或按返回取消。" width="780"/>

查看[快捷操作面板](docs/guide/usage.md#快捷操作面板)、[平板手势](docs/guide/usage.md#平板)和[手机投屏](docs/guide/usage.md#手机)。

## 兼容性说明

- 在 Android 6.0（API 23）上，1.0.3 的 BT 兼容层仅覆盖 32 位 ARM。当前 CI 的原生库校验覆盖 32 位 ARM、64 位 ARM 和 x86_64 安装包。个别设备无法加载 BT 原生库时，应用会跳过 BT 源，仍可使用在线源和网盘。Android 6 / 7 上，系统可能在应用退到后台后停止 BT 下载。
- 手机和平板可通过局域网与电视同步播放记录和订阅。依赖 Animeko 服务端的弹幕池及跨设备进度同步等功能不在本项目内，详见[与 Animeko 的区别](docs/guide/faq.md#和-animeko-有什么区别)。

## 从源码构建

准备 JDK 21、Android SDK Platform 37（`platforms;android-37.0`）和 Build Tools 36.0.0。首次构建需要联网下载 Gradle 和依赖。

```bash
git clone https://github.com/AsukaYaka/animated-waddle.git
cd animated-waddle
```

在仓库根目录的 `local.properties` 中设置 SDK 路径。更新仓库与文件名前缀已在 [gradle.properties](gradle.properties) 中配置。使用弹弹play 功能时，按[构建文档](docs/contributing/building.md#弹弹play)配置自己的应用凭据。

```properties
sdk.dir=/path/to/android-sdk
```

以 Android 6.0 的 32 位 ARM 电视为例，先在 Linux 上按[原生库说明](torrent/anitorrent/native/android6compat/README.md)准备 NDK、binutils 和 patchelf，再生成兼容库并构建 Debug APK。Actions 会自动执行这些步骤。

```bash
python3 torrent/anitorrent/native/android6compat/build.py --ndk "$ANDROID_HOME/ndk/27.2.12479018"
bash scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug \
  -Pani.android.legacy=true \
  -Pani.android.abis=armeabi-v7a
```

APK 输出到 `app/android/build/outputs/apk/defaultTv/debug/`。常规包去掉 `-Pani.android.legacy=true`。不指定架构时默认构建 `arm64-v8a`，要包含全部支持的架构请用 `-Pani.android.abis=all`。

[测试构建](.github/workflows/android-tv-ci.yml)按架构上传 APK。[正式发布流程](.github/workflows/release.yml)由版本标签触发，发布说明可以在 [docs/releases](docs/releases) 中维护。

## 反馈与参与

如果 Animated 让你在电视上追番更方便，欢迎点亮 ⭐，也欢迎[提交 Issue](https://github.com/AsukaYaka/animated-waddle/issues/new/choose)。反馈故障时请附设备型号、Android 版本、APK 文件名和复现步骤。请遮住账号、令牌和 Web 控制台二维码。

如发现许可证或权利归属问题，请在本仓库附上对应文件和来源，维护者会核实并处理。

[上游许可证 (AGPL-3.0)](LICENSE.txt) · [MITNC-1.1 许可证](LICENSE) · [Issue 提交说明](docs/issue-plan.md) · [开发文档](docs/contributing/README.md)
