# 客厅观看界面

电视界面的优先级是找到正在看的番、辨认遥控器焦点、继续播放。探索页保留继续观看在推荐行之前, 详情页以播放按钮为主操作。

## 视觉与交互

- 深色海报墙使用墨蓝底色 `#10141D`, 卡片占位、操作底板与面板逐层提亮。主题主色用于焦点和当前位置标记, 由用户的主题设置决定。
- 侧栏用窄主题色侧标表示当前页面, 用整行反色底表示遥控器焦点。收起时图标保留可访问名称与当前页语义, 展开时显示完整文字。
- 电视海报卡在缩放之外绘制对比描边。描边只随已有焦点动画绘制, 不增加持续动画或额外模糊层。固定焦点版式继续由容器绘制聚焦框。
- 电视海报番名为 14sp / 20sp 行高, 进度信息为 12sp / 20sp 行高, 组标题为 18sp / 25sp。番名块按实际行高预留两行, 系统字体缩放进入同一测量路径。
- 详情页首屏在标题下显示至多三行简介, 最高宽度 420dp。完整介绍仍在作品信息页。简介不参与方向键导航。
- 主播放按钮常态高对比填充, 聚焦时使用主题色并绘制描边。按钮下方的播放进度条使用页面前景色, 在深浅背景上均保持可见。
- 电视常规剧照选集卡将集号与标题分为两行, 看过的集显示勾并轻微压暗剧照。紧凑选集卡保留单行排列。

触屏使用原有字体、卡片和侧栏外观; 浅色主题沿用独立色板。已有播放、长按、焦点恢复与按键路由负责交互, 外观辅助函数不创建新的焦点目标。

## 代码入口

| 职责 | 位置 |
| --- | --- |
| TV 深色表面色 | `ui-foundation/.../theme/TvLivingRoomPalette.kt` |
| 海报文字层级 | `ui-tv/.../tv/TvLivingRoomTypography.kt` |
| 原生海报焦点描边 | `ui-tv/.../nativeview/TvNativePosterFocusOutline.kt` |
| 首页主操作 | `ui-tv/.../nativeview/TvLivingRoomHeroActions.kt` |
| 侧栏状态与外观 | `ui-tv/.../session/TvRailPresentation.kt` |
| 详情页简介 | `ui-tv/.../details/layout/TvDetailsHeroOverview.kt` |
| 选集文字测量 | `ui-tv/.../nativeview/TvNativeEpisodeRowView.kt` |

## 参考项目

参考交互原则与阅读层级, 应用实现及素材分别维护。

- [ZZZFun 的电视导航](https://github.com/zycczhang/ZZZFun/blob/main/lib/home_page.dart): 遥控器焦点与当前页面采用不同视觉状态, 深色页面衬托内容。
- [AnikenTV](https://github.com/gg-shub/anikentv): 项目说明中的 TV / Fire TV 遥控器操作与高对比焦点原则。
- [Jellyfin 电视详情页](https://github.com/jellyfin/jellyfin-androidtv/blob/master/app/src/main/java/org/jellyfin/androidtv/ui/itemdetail/FullDetailsFragment.java): 优先续播操作与默认播放落点。
- [Jellyfin 电视卡片](https://github.com/jellyfin/jellyfin-androidtv/blob/master/app/src/main/java/org/jellyfin/androidtv/ui/presentation/CardPresenter.kt): 标题、副标题的独立层级与聚焦时的长标题展示。

## 验证

`TouchSurfaceColorsTest` 验证深色表面层级、主题主色、浅色和触屏隔离; `TvLivingRoomTypographyTest` 验证 TV 两行测量契约及触屏指标。这两项由 Android host 回归 Actions 运行。

设备测试 `TvRailCurrentPageSemanticsTest` 检查焦点移动后当前页语义仍然正确, `TvNativeEpisodeRowTest` 检查双行选集在进度条、播放图标与长标题同时出现时的边界。设备测试需要 Android 设备或模拟器, host 测试不替代实际电视的外观检查。
