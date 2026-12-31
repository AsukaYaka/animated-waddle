# Fork 维护指南 (Android TV)

本仓库 Animated 基于 [GrahamZen/izuko-tv](https://github.com/GrahamZen/izuko-tv)，源自 [open-ani/animeko](https://github.com/open-ani/animeko)。应用及上游衍生部分按 AGPL-3.0 发布。独立辅助脚本中的 MITNC-1.1 标识见[许可范围](docs/contributing/license-map.md)。
本文档记录 fork 与上游的全部差异及其原因,供 rebase 上游时逐条核对。**每次 rebase 或新增改动后请更新本文档。**

## 一、架构总览

TV 适配已经做成**独立于其他平台的构建目标**,三层隔离:

| 层 | 载体 | 效果 |
|---|---|---|
| 构建变体 | `formFactor` flavor 维度 (`phone` / `tv`) | 两个独立 APK, TV 清单/入口/代码不进手机包 |
| 界面模块 | `:app:shared:ui-tv` (只有 android target) | 桌面端与 iOS 完全不编译 TV 界面 |
| 共享代码 | `AniUiBehavior` + 变体插槽 | 共享层**零处**设备判断 |

`Platform.isTv()` / `LocalIsAndroidTV` 已删除。共享代码里现在搜不到任何 TV 判定,
唯一例外见文末「已知遗留」。

隔离效果实测 (解析 APK 的 dex `class_defs` 表, 只数**已定义**的类):

| | 类总数 | TV 相关已定义类 |
|---|---|---|
| phone universal APK | 74580 | 2 (只有 no-op 接缝) |
| tv universal APK | 75445 | 814 |

phone 变体的合并清单里 `LEANBACK_LAUNCHER` / `android:banner` / `AniDreamService` /
`WRITE_EPG_DATA` / `software.leanback` 出现次数均为 0。

## 二、表达设备差异的三种机制

写新的 TV 适配时**按顺序**选择机制,越靠前越好:

### 1. 行为开关 `AniUiBehavior` (首选)

`app-platform .../ui/foundation/AniUiBehavior.kt`,12 个字段的不可变数据类,
经 `LocalAniUiBehavior` 下发。共享代码读的是**能力**而不是**产品**:
`focusDrivenNavigation`(方向键移动焦点/焦点恢复/弹窗初始焦点)、`showBackNavigationButton`、
`immersiveShell`、`panelsAsCenteredDialogs`、`supportsWindowedPlayback` 等。

**禁止**新增 `isTv` 之类的产品判断字段 —— 字段名必须描述交互能力,这样上游看到
`showBackNavigationButton = false` 就知道是「这个形态没有返回按钮」,而不是「这是电视」。

取值只有两处:`app/android/src/phone/kotlin/FormFactorSetup.kt` 给 `AniUiBehavior.Default`,
`src/izukoTv` 给 `ui-tv` 里的 `TvAniUiBehavior`。

### 2. 通用命名的共享组件

很多「TV 组件」其实不含遥控器逻辑(居中半透明面板、卡片网格弹窗、10 英尺布局参数),
它们属于共享设计系统,应当用中性名字放在共享模块里,由行为开关驱动:

| 原 TV 名字 | 现在 |
|---|---|
| `TvMediaSelectorDialog` | `ui-foundation .../widgets/AniCenteredPanelDialog.kt` |
| `TvDetailsDialogs.kt` | `ui-subject .../sections/CenteredDetailsDialogs.kt` |
| `TvInputModifiers.kt` | `ui-foundation .../AniClickable.kt` (`aniClickable` 等) |
| TV 焦点作用域 / 网格焦点 | `ui-foundation .../focus/` (`TvFocusScope` / `TvFocusGrid` / `TvGridFocusAdapters`) |
| `TvMediaSelector.kt` | `ui-mediaselect .../FocusMediaSelector.kt` |
| `TvEpisodesSection.kt` | `ui-subject .../sections/FocusEpisodesSection.kt` |
| `TvSortMediaSourceList.kt` | `ui-settings .../source/FocusSortMediaSourceList.kt` |
| `SubjectDetailsLayoutParams.Tv` | `.TenFoot` (10-foot UI 是行业术语) |
| `AniThemeDefaults.tvPageBackgroundColor` | `shellBackgroundColor` |
| `NavigationMotionScheme.calculateTv` | `calculateCrossfade` |

`Focus` 前缀 = 焦点驱动的变体,不等于电视专属(桌面键盘导航同样受益)。

### 3. 变体插槽 (整页替换才用)

整页布局差异太大时,共享页面暴露一个 `fun interface XxxVariant` + `staticCompositionLocalOf<XxxVariant?>`,
`null`(默认)走原布局。目前 6 个:

| 插槽 | 位置 |
|---|---|
| `MainScreenShellVariant` | `app:shared /ui/main/` |
| `EpisodeScreenVariant` | `app:shared /ui/subject/episode/` |
| `ExplorationPageVariant` | `ui-exploration /ui/exploration/` |
| `SearchPageVariant` | `ui-exploration /ui/exploration/search/` |
| `CollectionPageVariant` | `ui-subject /ui/subject/collection/` |
| `SubjectDetailsPageVariant` | `ui-subject /ui/subject/details/` |

注入点唯一:`app/android/src/izukoTv/kotlin/tv/TvPageVariants.kt`。
注意 `@Composable` 函数不能用 `::foo` 函数引用,必须写成显式 SAM lambda。

**依赖方向由构建系统物理保证**:`ui-tv` 只有 android target,任何多 target 模块的
`commonMain` 都无法依赖它,所以共享代码不可能反向引用 TV 页面。

## 三、焦点动线的铁律

以下每条都对应一个真机上出现过、且**静态审查看不出来**的 bug。写新的焦点逻辑前先过一遍。

### 1. 进页/返回恢复焦点不能挂 `LaunchedEffect(Unit)`

主页的三个 tab (探索/追番/播放历史) 从详情页快速返回时,整棵子树可能一直没被销毁
(TV 导航用 crossfade 过渡),`LaunchedEffect(Unit)` 不会重跑 —— **没有任何人发起恢复**。
而网格项在离开期间被销毁,焦点随之悬空,表现为返回后看不到焦点圈、按方向键才落到首项。

用 `lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED)`:生命周期信号与组合是否存活无关。
见 `TvCollectionPage` 里 `resumedBefore` 那段。独立导航目的地 (搜索页/详情页) 返回时会真的
重建,暂时不受影响,但不要依赖这一点。

### 2. 方向键在边界必须消费

按键处理器返回 `false` 会把事件交给默认方向搜索。在焦点组边界上、该方向没有候选时,搜索会
退出并重进焦点组,被外层 `focusProperties { onEnter }` 送到**首个可聚焦元素**。追番页末标签
按右因此绕回第一个标签,按住不放就无限循环。

规则:边界上返回 `true` (消费掉),组内还有候选才返回 `false`。反例是「行首按左」—— 那里
**要**不消费,让焦点落到侧边栏。

### 3. 跟随焦点的状态变更只认用户输入

「聚焦即选中」这类状态变更必须能区分「用户按键移来的焦点」与「焦点系统自行分配的焦点」——
二者在 `onFocusChanged` 里完全一样。焦点悬空时系统会把默认焦点塞给第一个可聚焦元素,
于是从卡片进详情页再返回会把选中 tab 改成第一个。

做法:左右键分支置一个 armed 标志,`onFocusChanged` 只在标志置位时才改状态并清除
(`TvCollectionPage.selectByFocusArmed`)。**靠时序门挡不住** —— `gridFocus.pending == null`
`!restorePending` 这类条件在快速返回时早已放开。

### 4. 落点必须走事件驱动作用域

页面级程序化送焦统一使用 `TvFocusScope`:目标未组合时请求保持 pending,目标锚点附着后单次
送达,只有锚点真实上报获焦才算完成。网格通过 `TvGridFocusState` 做滚动与动态锚点迁移。

每个 scope 必须同时安装 `Resolver()` 和页面根部的 `tvFocusNavSignal(scope)`。方向键/确认键
会取消在途请求,避免迟到的数据或导航转场把用户已经移走的焦点抢回来。禁止重新引入逐帧
`requestFocus`、固定延时或以 `requestFocus` 返回值作为“已经到位”的判据。

### 5. 整行/整列要给显式落点

全宽的行 (播放器进度条) 上下键交给空间搜索会落到**行中间**的元素。必须用
`focusProperties { up = ...; down = ... }` 指向目标行的首个元素;指向顺序常量的首项
(`TV_PILL_VISUAL_ORDER.first()`) 而不是写死符号,以后调顺序不会漏改。

### 6. 条件 modifier 尽量避开焦点节点之前

`.then(if (cond) Modifier.focusRequester(x) else Modifier)` 这类条件元素会让链上元素个数随
状态翻转。Compose 的节点链差异比对通常会复用后续节点,所以**多数情况无害**(实测不是上述任何
一个 bug 的成因),但它会让「谁挂着请求器」随时变化,排查时极难推理。能改成挂固定请求器
(`.focusRequester(if (cond) a else b)`,链结构恒定) 就改。

### 7. 按焦点分层的按键逻辑要记忆层级

「焦点不在页面任何地方」是一个**独立状态**,不能和「焦点在别的层」合并。凡页面上有 `Dialog` /
`Popup`(独立窗口,开着期间宿主窗口没有任何元素持有焦点,关闭后归还还要好几帧),现读
`hasFocus` 判层级必然在这段空档里判错——详情页返回键三级分层曾把「关弹窗那一瞬」判成「焦点在
选集页下方」,于是把用户往下送回卡片,白吃一次按键;紧接着的一次返回又撞上滚动动画未归零,
在「海报页 ⇄ 卡片页」之间来回。

同一类缺陷也出现在**布尔化的"可用性"标志**上:播放器选集条原来只有
`episodeStripAvailable: Boolean`,把「还在加载」和「确认没有分集」合成了一个 false,于是图标行
下键在数据到达前直接跳去详情页(用户按下键的意思明明是看选集)。改成三态
`TvEpisodeStripState`,加载中记下意图、就绪后自动兑现。**凡"没有 X"与"X 还没到"会导致不同
行为的地方,都不能用布尔。**

做法:各区块 `onFocused` 上报,页面存一个 `backLevel` 状态(`SubjectDetailsTvPage`),
**只在焦点确实落在某区块时更新**,空档沿用旧值。同时 `BackHandler(enabled = ...)` 的判据
**不要读动画中的量**(`scrollState.value`)——它在按下后仍会保持几百毫秒的旧值,而焦点已经
走了,两个量凑出的组合现实中不存在。顺带:读 `scrollState.value` 还会让整个作用域每帧重组。

### 8. 一个区块「能不能用」不要挂在增量数据源上

播放器选集条原先从详情页那套 `SubjectDetailsState` 读分集列表,于是「能不能选集」被绑在了
整套详情状态的组装上。真机分段计时:那套东西首次就绪耗时波动在 **88ms ~ 2.7 秒**,且**与条目
是否已在本地缓存无关**(同一条目冷 516ms / 热 806ms)——不是取数据慢,是这些协程在起播这一刻
跟种子引擎、解码器一起挤 `Dispatchers.Default`。表现就是唤出控制层后立刻按下键,选集条迟迟
不出来。

改成读播放器自己那条 `EpisodeViewModel.episodeListUiStateFlow`(播放会话的 info bundle,
**起播的必经之路**,没它连播哪一集都不知道),实测进屏后 **1~13ms** 就到,选集条在第一次组合
就报可用。TMDB 剧照/时长/简介仍走详情状态——它们没到只是卡片暂时无图,**不该反过来卡住整个
区块的可用性**。选数据源时先问一句:这个区块的可用性判据,是否落在了某条「可有可无」的流上。

同一次排查里的另一个坑:`stateIn(scope, WhileSubscribed(5000), ...)` 的惰性流,**如果唯一读它
的组件平时不组合(藏在 `AnimatedVisibility` 里),上游就一直没启动**。实测控制层隔 6.4 秒才
唤出的那次,数据早在 +0.8s 就齐了,这条流却一直等到 +6.49s 才发出第一个真值,白等 5.7 秒。
需要它跟着页面一起预热时,在进屏处挂一个空收集者(`collect { }`)即可。

## 四、构建

```
bash scripts/gradle-lock.sh :app:android:assembleDefaultTvDebug        # TV 调试包
bash scripts/gradle-lock.sh :app:android:assembleDefaultPhoneDebug     # 手机调试包
bash scripts/gradle-lock.sh :app:android:compileDefaultTvDebugKotlin
bash scripts/gradle-lock.sh :app:android:compileDefaultPhoneDebugKotlin   # 上游合并面, 必须一起编过
```

产物:`app/android/build/outputs/apk/defaultTv/debug/android-default-tv-<abi>-debug.apk`。

包名:正式版与预发布版的 `applicationId` 为 `io.github.asukayaka.animated.tv`(`applicationId` 为 `io.github.asukayaka.animated` + tv flavor 的 `applicationIdSuffix = ".tv"`),优化版 CI 测试包再加 `.ci` 后缀，debug 默认后缀 `.debug2`。CI、预发布和正式版的 `versionCode` 取 UTC 分钟时间戳。v1.0.3 与历史 CI 同签名，独立正式签名的配置及安装迁移见[打包说明](docs/contributing/building.md)。

**`assembleDefaultDebug` / `compileDefaultDebugKotlin` 这些名字已经不存在**(Gradle 会报
ambiguous),CI 与文档都必须写全变体名。

### Android 6 兼容包 (API 23)

Animated 的 CI、预发布和正式发布统一构建 API 23 兼容包，开启 core library desugaring。请先按[兼容库文档](torrent/anitorrent/native/android6compat/README.md)生成 API 23 原生库。常规包见[上游 Izuko TV](https://github.com/GrahamZen/izuko-tv/releases/latest)。

- **选源状态**：`MediaFetcher` 在打开数据源和收集分页结果时统一处理错误，保留验证提示与限流重试状态。
- **文件替换**：`SystemPath.moveTo` 在 JVM 缺少 NIO 原子移动时使用 `File.renameTo`。跨盘迁移由调用方先在目标卷准备临时文件，重命名失败保留原文件。
- **TLS 根证书**: Android 7.1.1 起系统信任 ISRG Root X1, Let's Encrypt 站点才能直连; Android 6 的系统
  信任库没有它, 且 API 24 才支持 `network_security_config`. 兼容包在 API 23 上用 `LegacyTrust`
  (utils/ktor-client) 在系统根之外补 ISRG Root X1/X2 与 SSL.com 2022 根, 覆盖 Ktor、直接创建的
  OkHttpClient 和 `HttpsURLConnection`; Ktor 的勾子在 `createDefaultHttpClient` 里。
  WebView 的 API 23 根证书兼容由 `LegacyWebViewTrust` 处理。
- **ONNX Runtime**: Android 依赖锁在 1.20.0 (1.21 起 AAR minSdk 24), 桌面仍用 1.22.0.
- **BT**: API 27 以下继续走进程内引擎 (见 `supportsTorrentServiceProcess`), 后台保活较弱。
- **Android 6 选源与 BT 修复**: `ChineseConverter` 在 API 23 走纯 Kotlin 字表 `ChineseSimplifier`（`android.icu` 仅在 API 24+ 的独立 `IcuTransliteratorProvider` 中引用），避免 `NoClassDefFoundError` 卡死选源；`0.2.0-izuko8-android6.2` 为四种 ABI 生成兼容库，提供 `getifaddrs`、`freeifaddrs`、`__pwrite_chk`。CI 核验两份 BT 库的动态依赖及最终 APK；`ManualBrowseState`/`MediaFetcher`/`SourceSelectionExtension` 对非取消 `Throwable` 做了兜底防止单源异常静默卡死。
- **兼容包**: `LEGACY_ANDROID_MIN_SDK` 决定系统版本下限，应用更新统一选择 `-legacy-` 包。
- **API 24/25 调用**: 兼容包 minSdk 降到 23 后, 新增代码要避免直接用 24/25 才有的 API, 或在
  `Build.VERSION.SDK_INT` 判断后再用; lint 的 NewApi 会指出不安全的调用。

### 同步上游基线说明

- 本仓库采用快照导入方式跟踪上游（不把上游全量历史并入本仓库 git 图，避免仓库膨胀数 GB）。仓库根目录的 `.upstream-base` 记录上次同步到的上游提交 SHA：本次为 `a4865a5`（[Izuko TV v1.1.0](https://github.com/GrahamZen/izuko-tv/releases/tag/v1.1.0)）。
- Animated 使用自己的发布工作流和 `docs/releases/` 更新说明，不套用上游多平台发布模板。默认补充源与可选规则源由 `Animated-subs` 的 `dist/v1/` 提供。订阅更新以稳定 ID 为准，两个不同 ID 的同站点源各自维护启停状态。
- 同步点使用上游已发布标签。若上游 `main` 仍停留在旧版本，先比对最新发布标签，避免回退已导入的快照。
- 局域网配对由 `TvPairingResponder` 统一处理，保留六位码、来源地址校验、限次和冷却。数据源配置可能含登录信息，首次选择同步内容时，数据源和网盘登录均需主动勾选。后台更新检查沿用安装包对应的更新通道。
- 两台设备间的 Bangumi 登录由用户主动选择，和数据源网站登录分开。Android 6 旋转屏幕时通过单语言接口保留应用语言，Android 12 及以上的触屏启动页使用 Animated 启动图标。
- Android 6 主进程的 `LegacyWebViewTrust` 为 WebView 默认信任库补充随包根证书，保留系统校验。CI 只验证兼容包。
- 后续再同步上游时：浅拉上游最新提交 `NEW` 后，以 `.upstream-base` 里的 `OLD` 为三方合并基线执行 `git merge-tree --write-tree --merge-base=OLD HEAD NEW`，解冲突后作为普通新提交提交，并把 `.upstream-base` 更新为 `NEW`（无需 force push）。
- 同步时保留的本 fork 要点：Android 6（API 23）legacy 兼容（`LegacyTrust`、`TorrentCacheMover` 回退、镜像 `agm.lat` 优先、ECH 并发 DoH）、Animated 品牌与图标、`io.github.asukayaka.animated.tv` 包名、`.github/actions/android6-native`、`android-tv-ci.yml`、`android-tv-tests.yml` 与 `release.yml`（不构建安装助手 `app/installer` 与旧上游工作流）、CI 测试包应用内更新（`CiUpdateChecker` / Token 弹窗 / 手动文件管理器安装入口）、自动选源失败重试（移植在新版 `SourceSelectionExtension` 中）。

## 五、fork 新增文件 (rebase 零冲突)

### TV 专属 (上游合并时整体保留)

| 文件 | 用途 |
|---|---|
| `app/shared/ui-tv/build.gradle.kts` | 只有 android target 的界面模块; 故意不套 `ani-mpp-lib-targets` |
| `ui-tv .../TvAniUiBehavior.kt` | TV 的 `AniUiBehavior` 取值 |
| `ui-tv .../ui/main/TvMainScreenLayout.kt` | TV 主页外壳 (侧边栏 + 内容区 focusGroup) |
| `ui-tv .../ui/exploration/TvExplorationPage.kt` | 沉浸式探索页 (hero 背景 + 轮播) |
| `ui-tv .../ui/exploration/search/TvSearchPage.kt` | TV 搜索页 |
| `ui-tv .../ui/subject/collection/TvCollectionPage.kt` | TV 追番页 |
| `ui-tv .../ui/subject/details/layout/SubjectDetailsTvPage.kt` | TV 详情页 (全屏背景 + 选集轮播); 含播放器内嵌变体 |
| `ui-tv .../ui/subject/episode/tv/` (TvEpisodeScreen / TvPlayerOverlayState / TvPlayerControls / TvPlayerPanels / TvPlayerEpisodeStrip / TvPlayerDetailsOverlay / TvPlayerSideSheets / TvPlayerFrameCapture) | TV 播放器 (Prime 风格): 单一状态机 + 根部唯一按键路由, 胶囊按钮浮出面板, 图标行下键唤出选集条, 详情页覆盖层 (视频作背景), 暂停帧捕获 |
| `ui-tv .../ui/foundation/session/TvNavigationSideRail.kt` | 可展开侧边导航栏 (主页+详情页共用) |
| `ui-tv .../ui/foundation/tv/TvCards.kt` | TV 卡片 |
| `app/android/src/izukoTv/AndroidManifest.xml` | leanback 入口 / banner / EPG 权限 / 屏保 service |
| `app/android/src/izukoTv/kotlin/FormFactorSetup.kt` | tv 变体接缝: 行为开关 + 装插槽 + 主屏频道初始化 |
| `app/android/src/phone/kotlin/FormFactorSetup.kt` | phone 变体接缝 (全部 no-op) |
| `app/android/src/izukoTv/kotlin/tv/TvPageVariants.kt` | 把 TV 页面塞进 6 个变体插槽 |
| `app/android/src/izukoTv/kotlin/tv/AniDreamService.kt` | TV 屏保 (Daydream) |
| `app/android/src/izukoTv/kotlin/tv/TvHomeChannels.kt` | 主屏预览频道 / 继续观看 |
| `app/android/src/izukoTv/res/drawable-nodpi/tv_banner.png` | 主屏图标 banner |

### 共享层新增 (通用能力, 手机/桌面同样使用)

| 文件 | 用途 |
|---|---|
| `app-platform .../ui/foundation/AniUiBehavior.kt` | 界面行为开关 |
| `app-platform .../navigation/MainPageRequest.kt` | `requestMainPage`: 弹回主页时经 SavedStateHandle 切 tab |
| `ui-foundation .../AniClickable.kt` | `aniClickable` / `aniCombinedClickable` (长按时长常量) |
| `ui-foundation .../FocusConstants.kt` | 焦点相关共享常量 |
| `ui-foundation .../focus/FocusHelpers.kt` `TvFocusScope.kt` `TvFocusGrid.kt` `TvGridFocusAdapters.kt` | 默认焦点容器、事件驱动焦点作用域、海报网格落点与过渡锚点 |
| `ui-foundation .../PlayerFrameHolder.kt` | 播放器暂停帧跨导航传递 (一次性消费) |
| `ui-foundation .../widgets/AniCenteredPanelDialog.kt` | 居中半透明大面板 |
| `ui-foundation .../widgets/AniScrollableTextDialog.kt` | 纯文字滚动弹窗 (详情页简介「显示更多」) |
| `ui-foundation .../widgets/AniBottomSheetDefaults.kt` | bottom sheet 统一样式 |
| `ui-mediaselect .../FocusMediaSelector.kt` | 焦点驱动的数据源选择列表 |
| `ui-settings .../source/FocusSortMediaSourceList.kt` | 焦点驱动的数据源排序 |
| `ui-subject .../sections/CenteredDetailsDialogs.kt` | 卡片网格弹窗 / 评论卡片弹窗 / 聚焦高亮卡 |
| `ui-subject .../sections/FocusEpisodesSection.kt` | 选集轮播/网格卡片 (从 `EpisodesSection` 拆出) |
| `ui-cache .../ForcedDarkTheme.kt` | 播放器内强制深色 |
| 6 个 `*Variant.kt` | 见上表 |

### 数据层新增

| 文件 | 用途 |
|---|---|
| `app-data .../network/TmdbImageService.kt` `TmdbEpisodeMatcher.kt` `StaleRefreshGate.kt` | TMDB 横版背景图/剧集缩略图 + DataStore 缓存 |
| `app-data .../network/BangumiSummaryService.kt` | bgm.tv 直连简介兜底 (Ani 服务器无数据时) |
| `app-data .../torrent/service/TorrentDiagnosticsServer.kt` | debug 构建 localhost 种子诊断端口 |
| `app-data .../mediasource/ChineseConverter.kt` (+各平台 actual) | 简繁转换 (中文条目匹配修复的一部分) |
| `app-data .../mediasource/rule/` | 规则源: 搜索/详情/播放三段步骤规则的通用网站数据源, 挑集与缓存复用 web-selector; `AniBakaRuleImporter` 导入 AniBaka 规则, `AniBakaSubscription` 让订阅地址能填 AniBaka 规则库 (注册各一行: `MediaSourceManager`、`MediaSourceCodecManager`、ui-tv `RemoteSources`; 订阅钩子在 `MediaSourceSubscriptionRequesterImpl`) |
| `app-data .../media/probe/MediaStreamProbe.kt` | 只取几十 KB 估出视频地址的分辨率 / 编码 / 码率 (mp4 读 moov; HLS 读列表、抽分片大小、分片头解 SPS) |
| `app-data .../mediasource/profile/SourceProfiles.kt` + `player/extension/SourceProfileExtension.kt` | 数据源画像: 播放时记开播用时、分辨率、码率、插播广告、规则源走没走 WebView、失败, 给出建议层级; 规则源大多要 WebView 时选源降一级。钩子: `ChainedMediaResolver` 记地址一行、`RuleMediaSource` 记 WebView 一行、`MediaSourceManager.mediaSourceTiersFlow` 一行、`EpisodeViewModel` 扩展列表一行、`CommonKoinModule` 启动加载一行、`SettingsRepository` 的 `readText` / `writeText`; 控制台显示与深度测试在 ui-tv `RemoteSourceProfiles` (`RemoteSources` 列表两行 + 路由一行, `RemoteControlPage` 拼接与 rowHtml / 点击各一行) |
| `app-data .../mediasource/subscription/SubscriptionRenames.kt` | 订阅更新保留用户的修改: 认出改了名的源原地更新; 顺序只在设置「订阅更新时恢复订阅里的顺序」(`MediaSelectorSettings.restoreSubscriptionOrder`) 打开时恢复。钩子: `MediaSourceSubscriptionUpdater` 的对比一行与 `restoreOrder` 参数 (`CommonKoinModule` 传设置), 电视设置页「订阅」一项, 控制台订阅卡片 (`RemoteSubscriptions` `api/sources/subs/restore-order`) |
| `app-data .../mediasource/subscription/BundledSubscriptions.kt` | 自带订阅 (网盘协议、挑过的在线源与需网站登录的规则源订阅) 与不再默认给的上游订阅 (Animeko 在线源): 新装的默认订阅、已装的启动时对齐一次，每个地址只补一次且用户删除后不加回 (钩子: `MediaSourceSubscriptionsSaveData.Default` 一行、`CommonKoinModule` 启动处一行) |
| `app-data .../mediasource/rule/SiteLogin.kt` + `AndroidSiteLogins.kt` + ui-tv `SiteLoginDialog.kt` | 规则源网站登录: `SiteLogins` 按 HTTPS 域名登记可信站点，登录状态按站点隔离并与手动开关分开，指定站点在登录、复核与播放时共用 Windows Chrome UA；`AndroidSiteLogins` 用与播放相同的 WebView 存储另开窗口核对个人页与标题，验证记录只存布尔值、冷启动后重新验证；未验证通过时暂停该站搜索、浏览与播放解析 (`RuleMediaSource`、`MediaFetcher`、tv 设置 `TvSettingsEntriesSources` 与 Web 控制台 `RemoteSources`/`RemoteControlPage` 各几行钩子)；`JsonEpisodes.urlTemplate` 支持 `{episodeIndex}` (线路内从 1 开始的集号) |
| `app-data schemas/.../22.json` | 数据库迁移 (种子按集存文件选择) |

### CI

| 文件 | 用途 |
|---|---|
| `.github/workflows/release.yml` | Android TV 正式版 release 流程（`v主.次.修订` 标签触发，自动生成并附带更新日志，构建常规与 legacy APK） |
| `.github/workflows/android-tv-ci.yml` | Android TV CI 测试构建（上传按 ABI 分开的 Actions artifacts，版本号基于最新正式版递增为 `<次修订+1>-alpha日期.runId`） |

### 文案 / rebase 工具

| 文件 | 用途 |
|---|---|
| `app-lang .../res/values*/strings_izuko.xml` (4 份) | fork 新增的文案; 新 key 一律写这里, 不写 `strings.xml` |
| `scripts/fork-rebase.sh` `scripts/rebase/` | 追上游的流程脚本与冲突自动规则, 见第七节 |

## 六、修改的上游文件及原因

### 构建 / CI

| 文件 | 原因 |
|---|---|
| `settings.gradle.kts` | include `:app:shared:ui-tv` |
| `gradle/libs.versions.toml` | `androidx-tvprovider` 等依赖 |
| `app/android/build.gradle.kts` | `formFactor` flavor 维度 + `tvImplementation`(约 +21 行) |
| `app/shared/app-platform/build.gradle.kts` | `ani.tmdb.api.token` BuildConfig 字段 |
| `.github/workflows/android-tv-tests.yml` | 主分支 CI 与发布共用的 Android 主机回归测试，范围由 `scripts/android-tv-tests.py` 维护 |
| `ci-helper/build.gradle.kts` / `buildSrc .../ciHelperTasks.kt` | 上传目录改 `defaultTv`; 剥掉文件名里的 `tv-` 段以保持 release 资产名不变 |
| `ci-helper/release-template.md` / `README.md` | fork 下载链接与 TV 说明 |

`.github/workflows/release.yml` 从 main 手动发布 `vX.Y.Z-beta.N` 预发布或 `vX.Y.Z` 正式版，检查每个 APK 的版本、签名、包名、最低 SDK 与实际架构。Android 设备架构列表为空时，更新器只选择对应系统版本的 universal 包。测试构建走 `.github/workflows/android-tv-ci.yml`。详见[发布说明](docs/releases/README.md)。

### 主壳 / 导航 / 主题

| 文件 | 原因 |
|---|---|
| `activity/MainActivity.kt` | 仅 12 行接缝: `formFactorUiBehavior` / `InstallFormFactorUi` / `onFormFactorActivityCreated` |
| `ui/main/MainScreen.kt` | 外壳变体插槽; 双击导航滚顶; 顶栏显隐读行为开关 |
| `ui/main/AniAppContent.kt` | 焦点兜底循环 (`focusDrivenNavigation`); 观察 `MAIN_REQUESTED_PAGE_KEY` 切 tab |
| `ui/main/AniApp.kt` | `uiBehavior` 参数; 拦截未消费 BACK 键 (框架会映射成 `FocusDirection.Exit` 抢焦点) |
| `navigation/AniNavigator.jvm.kt` / `.ios.kt` | `popBackOrNavigateToMain` 弹回前调 `requestMainPage` |
| `ui/foundation/theme/AppTheme.kt` | `shellBackgroundColor`; 焦点指示 (`LocalIndication`) |
| `animation/AniMotionScheme.kt` / `NavigationMotionScheme.kt` | 交叉淡入动效 (`calculateCrossfade`) |
| `platform/AniBuildConfig.kt` | `tmdbApiToken` 配置项 |
| `platform/CommonKoinModule.kt` | 注册 TmdbImageService / BangumiSummaryService; 数据库迁移 |
| `data/persistent/SettingsStore.kt` | tmdbImageCacheStore |
| `data/models/preference/ThemeSettings.kt`、`ui/settings/tabs/theme/ThemePreferences.kt` | 沉浸式探索页开关 |

### 焦点/按键散点适配 (改动小、模式统一)

`ExplorationScreen` `ScheduleScreen` `SearchFilter` `SearchPage` `SearchPageResultColumn`
`SubjectPreviewItem` `SuggestionSearchBarState` `TrendingSubjectsCarousel` `CollectionPage`
`SubjectCollectionsColumn` `EditCollectionTypeDropDown` `EditableSubjectCollectionTypeButton`
`SubjectCollectionTypeButton` `SubjectProgressButton` `EpisodeListItem` `PeopleDetailsPage`
`PeoplePreview` `RelatedSubjectsRow` `SubjectDetailsSections` `SubjectPeopleSections`
`EpisodesSection` `CommentColumn` `SliderItem` `SorterState` `AppSettingsTab` `ProfilePopup`
`ProfilePopupLayout` `SettingsScreen` `WelcomeScreen` `OnboardingScreen` `TopAppBarGoBackButton`
`MediaSelectorFilters` `MediaSelectorItem` `MediaSelectorView` `MediaSourceResultsView`
`CacheManagementScreen` `CacheGroupDetailsPage` `EpisodeGrid` `PaginatedEpisodeList`
`EpisodeListSection` `EpisodeDetails`
— 均为: 可聚焦化、D-pad 键处理、读行为开关调整顶栏/形状/背景、焦点恢复。逐个 hook 很小;
冲突时按语义重加。**收敛已有内联逻辑时禁止「顺手统一」细微语义**(`onPreviewKeyEvent` vs
`onKeyEvent`、KeyDown vs KeyUp 等差异都是调试出来的),改完必须真机验证对应页面。

### 行内语义性修改 (rebase 冲突时需重点理解)

| 文件 | 原因 |
|---|---|
| `ui/subject/episode/EpisodePage.kt` | 仅一处 `EpisodeScreenVariant` 插槽 (TV 播放器全在 `ui-tv`) |
| `ui/subject/episode/EpisodeViewModel.kt` | 新增 `episodeListUiStateFlow` (播放会话 info bundle → `EpisodeListUiState`), 供 TV 选集条脱离详情状态取分集列表, 见铁律 8 |
| `video-player .../PlayerControllerBar.kt` | `OptionsSwitcher` 下拉的焦点支持 (popup focusable + 首项自动聚焦 + 返回键关闭 + 聚焦高亮) |
| `video-player .../SubtitleSwitcher.kt` | 功能性: 用户字幕选择记忆+重放; 另 `onExpandedChanged` 透传 + popup focusable |
| `video-player .../AudioSwitcher.kt` `VideoSideSheets.kt` | popup focusable 一行; `close()` 关闭方法 (TV 根路由返回键用) |
| `EpisodeVideoSideSheet` `EpisodeVideoSettings` `EpisodeSelectorSideSheet` | 侧边抽屉焦点导航; `EpisodeSelectorState` 加 `selectPrev`/`hasPrevEpisode` (选集抽屉本身已不用, 但状态类在用) |
| `episode/details/DanmakuListSection.kt` `EpisodeDetails.kt` `DanmakuMatchInfoGrid.kt` | `DanmakuSourceChips`/`DanmakuTimeShiftDialog`/`renderDanmakuServiceId` 改 public 供 TV 弹幕面板复用; 时移对话框按键适配 |
| `ui-cache .../SubjectCacheScene.kt` | 从播放器进入时用暂停帧 + 半透明遮罩作背景 (`PlayerFrameHolder` 一次性消费) |
| `ui-cache .../CacheListGroup.kt` | `EpisodeCacheActionIcon` 重写: 节点稳定 + 事件驱动焦点夺回; `panelsAsCenteredDialogs` 时底部抽屉改居中大弹窗 |
| `sections/ViewAllSheet.kt` `SubjectReviewsSection.kt` `person/PeopleDetailsSections.kt` | `panelsAsCenteredDialogs` 时 ModalBottomSheet 改居中卡片网格弹窗 (手机/桌面路径原样) |
| `person/PeoplePreview.kt` `PeopleDetailsPage.kt` | 预览由贴边窗改居中大弹窗、初始焦点给「打开完整页面」; 顶部内容聚焦时滚动归零 |
| `ui-settings .../source/MediaSourceGroup.kt` | item/三点按钮完全接管确认键 (KeyUp 派发, 长按进排序); 排序模式切换 |
| `ui-subject .../details/*` (Page/State/StateFactory/StateLoader/MultiColumnPage/LayoutParams) | TMDB/bgm 简介兜底链、背景图、`MultiColumnScaffold` 等改 public 供 TV 页复用; `videoBackground`/`onClickCacheOverride` 透传 + `containerColor` 参数化 |
| `ui-settings .../update/UpdateChecker.kt` `UpdateNotifierHost.kt` `AppUpdateViewModel.kt` `NewVersionDialog.kt` | 更新源指向本 fork release; `autoInstallUpdates` 行为 |
| `tools/update/AndroidUpdateInstaller.kt` | FileProvider 安装 APK |
| `app-data .../captcha/CaptchaBrowser.kt` `InteractiveSolveDialog.kt` `WebViewCaptchaBrowser.kt` (+desktop/test 签名同步) | 验证码虚拟光标: `View(onExitRequest, onConfirmRequest)` 默认参数扩展 |
| `app-lang` / `app/shared` `strings.xml` | 改写部分上游文案的措辞 (`app/shared` 那份另有远程保活通知两条新增); `app-lang` 的新增文案都在同目录 `strings_izuko.xml`。rebase 时按 key 合并, 见第七节 |

### 平台无关修复 (上游 PR 候选 — 合并后从本表删除)

| 文件 | 修复 |
|---|---|
| `TorrentCacheInfoDao.kt` (+Dao 测试) `AniDatabase.kt` `TorrentMediaCacheEngine.kt` `TorrentMediaResolver.kt` (+SelectVideoFile 测试) | 种子按集存储文件选择,修多集合集选错文件/S00 特别篇撞集号 |
| `AbstractMediaCacheEngine.kt` `TorrentMediaCacheStorage.kt` | 缓存列表: 删除被并发刷新悄悄撤销、启动时已完成缓存不显示 |
| `GetSubjectRecommendationFlowUseCase.kt` | 过滤服务器注入的广告条目 |
| `SubjectCollectionRepository.kt` `MediaListFilters.kt` `LabelFirstRawTitleParser.kt` (+测试) + ChineseConverter | 中文条目名/别名匹配、标题解析 |
| `BaseJellyfinMediaSource.kt` | Jellyfin 外挂字幕流 |
| `MediaSelectorSettings` `MediaAutoSelector` `VideoResolverSettings` | 快速选源默认先等 10 秒，累计 30 秒允许模糊匹配；网页每轮解析默认 20 秒，用户可选至 60 秒，规则自行申请最多 30 秒 |
| `ThrottledSourceLoadControl.kt` `OnlineRebufferPolicy` | 播放时普通 HTTP 点播预读上限 120 秒，限速网盘 180 秒；普通 HTTP 点播在相邻卡顿间隔不超过 90 秒时从第二次起等待 5、10、20、30 秒的媒体数据并提示换源 (保留加载字节上限；网盘限速策略独立) |
| `AniTorrentService.kt` `TorrentServiceConnectionManager.kt` | 种子服务修复/诊断 |

## 七、Rebase 工作流

用 `scripts/fork-rebase.sh` 一趟重放整栈 (各子命令的注意事项写在脚本文件头):

```
./scripts/fork-rebase.sh preflight   # 这次会在哪打架, 不动任何东西
./scripts/fork-rebase.sh dryrun      # 内存里整栈重放, 报告自动规则处理完还剩几处要人手 (不动任何东西)
./scripts/fork-rebase.sh run         # 打备份 tag + 重放; 停下时先自动处理机械冲突
./scripts/fork-rebase.sh continue    # 解完要人手的那处、git add 之后接着走
./scripts/fork-rebase.sh verify      # range-diff 逐条对照重放前后
```

自动处理的只有结果唯一的几类冲突, 其余照旧停下来给人:

- 目录改名 (如上游把 `src/main` 挪到 `src/default`): `merge.directoryRenames=true`, 跟着挪;
- `res/values*/strings.xml`: 按 key 三方合并 (`scripts/rebase/merge-android-strings.py`), 相邻的行各改各的不算冲突;
- fork 删掉的文件上游又改了: 保持删除;
- `scripts/rebase/take-fork.txt` 里 fork 整体重写过的文件: 整份取 fork 版;
- `.kt` 里每个冲突块都只是「两侧各自新增」或「两侧只动 import」: 取并集 (`scripts/rebase/union_resolve.py`)。

合并驱动与属性装在本地 (`.git/config`、`.git/info/attributes`), 子命令会自动装。改了规则跑
`scripts/rebase/test_*` (两个 Python 单测 + 一个在临时仓库里真跑 rebase 的集成测试)。

- `git rerere` 已启用 (`rerere.enabled` + `rerere.autoupdate`),重复冲突自动重放上次解法。
- 新增文案写进 `strings_izuko.xml`; tv 形态的源码在 `app/android/src/izukoTv` (上游 TV 客户端的
  tv flavor 占着 `src/tv`)。两者都是为了不和上游撞。
- fork 提交按功能归组;新改动用 `git commit --fixup <hash>` +
  `GIT_SEQUENCE_EDITOR=: git rebase -i --autosquash <hash>^`。
- 上游整文件重构(如 captcha 重写、页面 redesign)时,不要硬合文本: 先接受上游版本,
  再按本文档记录的「改动原因」在新架构上重新实现。
- rebase 后验证: `compileDefaultTvDebugKotlin` **和** `compileDefaultPhoneDebugKotlin` 都要过
  (phone 编不过通常意味着 TV 代码漏进了共享层),再按下节分区在 TV 真机抽测。
- 签名密钥和密码放在仓库之外。`.gitignore` 包含 `*.keystore`、`*.jks`、`*.p12` 等规则。提交前检查暂存清单，排除录屏、验证截图和敏感文件。

## 八、TV 真机验证分区 (rebase 后抽测)

1. 主页: 侧边栏展开/收起、切 tab、返回键回探索页、头像动作
1b. 追番页焦点 (回归面最大): 各标签选**靠后需要滚动**的卡进详情页再返回 (分「正常速度」
   与「按下确认立刻按返回」两种), 应回到原卡且不切标签; 按住左右键到边界应停住不循环;
   标签上下键进出网格; 数据还没加载出来时快速按方向键 (焦点应归用户, 不被拽回)
2. 探索页: hero 轮播、卡片导航、按返回退出
3. 详情页: 选集轮播/网格弹层、简介兜底 (找一个 Ani 服务器无简介的条目)、侧边栏遮罩
4. 播放器 (Prime 风格): 确认键播放暂停并唤出控制层、上下键仅唤出、左右键快进退;
   胶囊按钮浮出弹幕列表/推荐/评论面板 (条目吸底, 下键回按钮, 返回回进度条);
   图标行下键进详情页覆盖层 (视频背景, 选集切换当前集, 返回回纯视频);
   弹幕发送展开框、倍速/比例/字幕下拉、选集/弹幕设置/数据源侧边抽屉、OP/ED 跳过、
   三个点→缓存页 (暂停帧背景)、5 秒自动隐藏 (暂停时常驻)
5. 缓存页: 列表操作按钮焦点不丢、多选工具栏、删除后不复活
6. 设置: 滑条上下键离开、数据源长按排序、验证码 WebView 虚拟光标
7. 更新: 检查更新指向 fork release、下载安装
8. 系统级 (改过 flavor 清单后必测): 主屏预览频道、屏保、leanback 启动器图标

## 九、已知遗留

发布回归包含备份凭据筛选、跨设备字幕 URI、暂停与断连检测时序、文件分享并发上限及 HTTP 响应资源释放。Android host 测试在 Actions 中执行，失败堆栈写入日志，XML 与 HTML 报告保留七天。后台刷新任务归服务生命周期所有，服务销毁时取消。

- `app-data .../captcha/WebViewCaptchaBrowser.kt` 仍直接问系统 `UiModeManager` 判断遥控器:
  对话框宿主挂在 `AniApp` 的 overlay 槽位,拿不到 `LocalAniUiBehavior`。Android-only 且自洽,
  改动前需要能复现验证码流程。
- TMDB 背景图依赖 `ani.tmdb.api.token`(local.properties / CI secret),上游若合并需要自备
  token,否则详情页无横版背景与剧集缩略图。
- Actions 工作流由本 fork 手写。同步后核对 `.github/workflows` 和 `.github/actions` 与同步前的差异，保留本仓库的构建、测试与签名流程。
