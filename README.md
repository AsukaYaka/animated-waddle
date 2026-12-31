<div align="center">

<img src="app/shared/src/androidMain/res/drawable-nodpi/ic_launcher_foreground.png" alt="Animated 图标" width="176"/>

# Animated

**为大屏设计的追番客户端，支持 Android 6.0 及以上的电视、盒子、手机和平板**

| 下载 / 更新 | 安装指南 | 应用许可证 | 上游项目 |
|:---:|:---:|:---:|:---:|
| [![正式版](https://img.shields.io/github/v/release/AsukaYaka/animated-waddle?label=Download&labelColor=37656c&color=24464c)](https://github.com/AsukaYaka/animated-waddle/releases/latest) | [![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3ddc84?logo=android&logoColor=white)](docs/guide/install.md) | [![AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue)](LICENSE.txt) | [![Izuko TV](https://img.shields.io/badge/GrahamZen%2Fizuko--tv-181717?logo=github&logoColor=white)](https://github.com/GrahamZen/izuko-tv) |

</div>

> [!NOTE]
> Animated 基于 [Izuko TV 1.1.0](https://github.com/GrahamZen/izuko-tv/releases/tag/v1.1.0)，源自 [Animeko](https://github.com/open-ani/animeko)。本项目独立维护，与 GrahamZen 和 OpenAni 无隶属关系，也未获其背书。遇到问题请在[本仓库反馈](https://github.com/AsukaYaka/animated-waddle/issues/new/choose)。

## 功能

- **找番与追番**　用遥控器浏览海报墙、看推荐和新番时间表，也可按关键词、标签和年份搜索。条目信息和评论来自 [Bangumi](https://bgm.tv/)，登录后可同步收藏和已看集数，也可以先用本地用户。
- **数据源**　支持在线源、规则源、BT、网盘、WebDAV / NAS、Jellyfin / Emby 和本地文件。视频由你选择的数据源提供，Animated 不托管视频。
- **订阅管理**　默认添加 [Animated-subs](https://github.com/AsukaYaka/Animated-subs) 的补充源订阅，保留已有订阅；已添加过的订阅不会重复添加。需要网站登录的数据源在「设置 → 数据源管理」的对应网站登录项完成验证，详见[数据源登录](docs/guide/usage.md#数据源登录)。
- **播放器**　支持进度预览、长按倍速、自动连播和 BT 边下边播。普通在线点播连续卡顿时会逐步增加缓冲量，并提示换源。
- **弹幕**　默认从[弹弹play](https://www.dandanplay.com/)获取弹幕，可在播放器里关闭。也可导入本地 XML / JSON 弹幕，或添加兼容服务器。
- **手机控制台**　手机和电视连到同一局域网，扫码即可在浏览器里打字搜索、登录 Bangumi、控制播放、管理订阅和缓存。
- **多用户与换机**　家人可以各自使用 Bangumi 账号或本地用户，分开保存收藏和观看进度。支持导出设置备份，也能在可信的家庭网络里把用户、设置和数据源迁到新电视。
- **安卓手机和平板**　手机使用竖屏界面，平板播放页可分栏看视频和评论。手机端与电视配对后，可以把视频交给电视播放，同步播放记录和订阅，也能在配对设备间播放已下载的剧集。
- **电视系统集成**　支持主屏幕频道、屏保和应用内更新。

## 界面预览

以下截图和[播放器演示](https://github.com/user-attachments/assets/7f9fe051-a904-4157-a317-b13284390fec)来自 Izuko TV，展示两个项目共有的界面。

| <img src=".readme/images/features/tv-explore-hero.png" alt="电视探索页的热门动画轮播和推荐" width="380"/> | <img src=".readme/images/features/tv-explore-more.png" alt="根据收藏推荐相似作品" width="380"/> |
|:---:|:---:|
| 探索页的热门动画和推荐 | 在「因为你喜欢」里发现相似作品 |
| <img src=".readme/images/features/tv-details.png" alt="作品详情页的评分、标签和收藏人数" width="380"/> | <img src=".readme/images/features/tv-details-episodes.png" alt="分集剧照与单集简介" width="380"/> |
| 详情页的评分、标签和收藏人数 | 分集剧照和单集简介 |
| <img src=".readme/images/features/tv-poster-wall.png" alt="电视海报墙" width="380"/> | <img src=".readme/images/features/tv-web-console.png" alt="电视上显示的 Web 控制台扫码入口" width="380"/> |
| 可调整海报大小的海报墙 | 用手机扫码打开 Web 控制台 |
| <img src=".readme/images/features/tablet-explore.png" alt="平板探索页" width="380"/> | <img src=".readme/images/features/tablet-player-comments.png" alt="平板分栏播放和评论" width="380"/> |
| 平板上滑动浏览推荐 | 左边看视频，右边看单集评论 |

追番页、搜索页、主屏幕频道和屏保等更多截图见[界面预览](docs/guide/screenshots.md)。

## 下载安装

[正式版下载](https://github.com/AsukaYaka/animated-waddle/releases/latest) · [预发布版下载](https://github.com/AsukaYaka/animated-waddle/releases)

Animated 从 1.0.6-beta.1 起仅提供 Android 6.0 及以上系统通用的 `legacy` 兼容包。需要常规包请前往[上游 Izuko TV](https://github.com/GrahamZen/izuko-tv/releases/latest)。两个应用单独安装，数据独立。

在发布页的 Assets 中按**系统架构**选择文件名带以下后缀的 APK。64 位芯片也可能运行 32 位系统。不确定时选通用包。

| 通用包 | 32 位 ARM | 64 位 ARM | x86_64 |
|:---|:---|:---|:---|
| `legacy-universal.apk` | `legacy-armeabi-v7a.apk` | `legacy-arm64-v8a.apk` | `legacy-x86_64.apk` |

Android 8.1 及以上系统的旧版 Animated 可能检查不到兼容包。使用 1.0.4 至 1.0.5 正式版或预发布版的用户可手动下载新版覆盖安装一次。1.0.3 及旧签名用户请先阅读迁移说明。

### 更新与迁移

- **正式版**　日常使用，在「设置 → 软件更新」检查更新。
- **预发布版**　在 [Releases](https://github.com/AsukaYaka/animated-waddle/releases) 找带 **Pre-release** 标记的版本。从 1.0.4-beta.1 起，正式版与预发布版共用包名和签名，可以覆盖安装版本码更高的包。
- **CI 测试版**　打开 [Android TV CI](https://github.com/AsukaYaka/animated-waddle/actions/workflows/android-tv-ci.yml) 中成功的主分支构建，在 Artifacts 下载对应的 ZIP，解压后安装。CI 包可与正式版或预发布版同时安装，数据各自独立。

**从 1.0.3 或旧签名测试版升级**时，请先查看[签名迁移说明](docs/guide/install.md#从旧签名迁移)。旧签名的安装包无法直接覆盖升级，卸载前请备份设置和重要数据。解析错误、签名冲突或电视拦截安装等问题见[安装排障](docs/guide/install.md#装不上怎么办)。

## 使用说明

在电视上选中海报，按一次确定看简介，再按一次进入详情页。在播放器里按 **↑** 选源，按 **↓** 显示进度条，长按确定键临时倍速。

在播放器以外，**长按返回键或播放键**打开快捷操作面板。用手机扫描右上角的二维码，就能在浏览器里管理电视。

<img src="docs/guide/images/remote-player.svg" alt="播放器遥控器指南。上键选源，下键显示进度条，左右键快退或快进，确定键播放或暂停，长按确定键临时倍速。" width="780"/>

更多操作见[使用指南](docs/guide/usage.md)，包括[添加订阅](docs/guide/usage.md#添加订阅)、[数据源登录](docs/guide/usage.md#数据源登录)、[平板手势](docs/guide/usage.md#平板)和[手机连接电视](docs/guide/usage.md#手机)。

## 常见问题

- [和 Animeko 有什么区别？](docs/guide/faq.md#和-animeko-有什么区别)
- [视频从哪里来？](docs/guide/faq.md#视频从哪里来)
- [为什么播放器里只有几个源？](docs/guide/faq.md#为什么播放器里只有几个源)
- [电视看一会儿就缓冲怎么办？](docs/guide/faq.md#电视看一会儿就缓冲怎么办)
- [连不上 Bangumi 怎么办？](docs/guide/faq.md#连不上-bangumi-怎么办)
- [弹幕从哪里来？](docs/guide/faq.md#弹幕从哪里来)

## 参与开发

欢迎提交 PR。项目采用 Kotlin Multiplatform 和 Compose Multiplatform，电视界面在 [`app/shared/ui-tv`](app/shared/ui-tv) 模块。BT 引擎使用 [libtorrent](https://libtorrent.org/)，Android 播放器基于 [Media3 ExoPlayer](https://developer.android.com/media/media3/exoplayer)。

[开发文档](docs/contributing/README.md) · [从源码构建](docs/contributing/building.md) · [与 Izuko TV 的差异](FORK.md) · [版本记录](https://github.com/AsukaYaka/animated-waddle/releases)

## 许可证与致谢

应用代码及其上游衍生部分按 [AGPL-3.0](LICENSE.txt) 发布，保留上游版权声明。明确标有 `LicenseRef-MITNC-1.1` 的独立辅助脚本适用 [MITNC-1.1](LICENSE)。第三方依赖与资源遵循各自的许可。详情见[许可范围](docs/contributing/license-map.md)。

规则源的步骤式写法参考了 [AniBaka](https://github.com/AniBakaBaka/AniBaka)，支持导入其 `anx-rule/2` 格式的规则。规则归各自作者所有。

感谢 [Izuko TV](https://github.com/GrahamZen/izuko-tv) 和 [Animeko](https://github.com/open-ani/animeko) 的维护者与贡献者，以及提供 Bangumi 条目信息和弹弹play 弹幕的社区。
