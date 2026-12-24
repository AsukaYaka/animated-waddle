# Issue 提交方案（Animated / animated-waddle）

本文档给出本仓库当前状态下**完整可执行**的 Issue 提交方案：去哪里提、用哪个模板、打什么标签、正文怎么写、如何附日志与版本信息，以及基于当前代码与发布状态整理好的首批可直接提交的 Issue 草稿。

---

## 1. 提交入口与基本原则

- **提交仓库**：`AsukaYaka/animated-waddle` → [New Issue](https://github.com/AsukaYaka/animated-waddle/issues/new/choose)
- **不要提交到上游**：本仓库已从 `GrahamZen/izuko-tv`（最终上游 `open-ani/animeko`）分叉，包名为 `io.github.asukayaka.animated.tv`，更新仓库指向 `AsukaYaka/animated-waddle`。与上游 Animeko 相关的特性（弹幕池、一起看、跨设备进度同步等）本 fork 不提供，也不在上游仓库反馈 fork 的兼容问题。
- **先搜后提**：先按关键词搜索 open / closed Issues，已有问题点 👍 或补充新事实，不重复开单。
- **一单一事**：一个 Issue 只描述一个问题或一个需求，便于分配标签、追踪和关闭。
- **区分 Bug 与需求**：
  - 行为与预期不符、崩溃、更新/安装失败、播放异常 → 选 **Bug 报告**（Issue type: `Bug`）。
  - 希望新增能力或改进交互 → 选 **新特性与建议**（Issue type: `Feature`）。
  - 添加偏开放的平台（Jellyfin / Emby / WebDAV 等）数据源 → **新增数据源**模板（普通视频网站不支持）。
  - 简单问答或不明确现象 → 可直接用空白 Issue（已开启 `blank_issues_enabled: true`）。

---

## 2. 标签（Labels）与 Issue Type 使用规范

当前仓库已有的标签是：`bug`、`enhancement`、`documentation`、`question`、`accessibility`、`duplicate`、`good first issue`、`help wanted`、`invalid`、`wontfix`。

模板与手动开单按下表打标签（不使用上游 Animeko 组织专属的 `t:`、`s:`、`P1/P2` 标签，也不使用仅组织成员可见的 `Priority` 字段）：

| 类型 | Issue Type（个人账号仓库已支持） | 默认 Labels | 标题前缀 |
|---|---|---|---|
| 缺陷 | `Bug` | `bug`（涉及 TV 焦点/遥控可加 `accessibility`） | `[Bug]` 或 `[Android 6]` |
| 新功能/改进 | `Feature` | `enhancement` | `[Feature]` |
| 文档问题 | 空白或 `Task` | `documentation` | `[Docs]` |
| 更新 / CI / 发布问题 | `Bug` 或 `Task` | `bug` / `enhancement` | `[Update]` / `[CI]` |
| 新增数据源 | 使用 `new-source.yml` | `enhancement` | `[Source]` |

优先级写在**标题或正文首行**即可（推荐：`优先级：高 / 中 / 低`），判定标准：
- **高**：启动崩溃、覆盖安装失败或丢数据、更新检查把用户升级到死循环版本、核心播放流程普遍不可用。
- **中**：特定系统版本（如 Android 6）的兼容问题、有绕行方案的播放/界面异常、影响体验的新需求。
- **低**：文案、轻微 UI 间距、低频边缘场景优化。

---

## 3. 标题与正文结构规范

### 标题格式

```
[模块] 一句话说清「什么条件下发生了什么」
```

示例：
- `[Update] CI 包无法覆盖安装 release 1.0.2（包名后缀不同）`
- `[Android 6] 进入播放页 10 秒后黑屏但声音正常`
- `[CI] 希望 CI artifact 在应用内更新时按设备 ABI 自动选包`

### 正文必含信息（Bug）

1. **当前版本号**：在「设置 → 软件更新」或「关于」里看，注意区分正式版（如 `1.0.2`）与 CI 版（如 `1.0.3-alpha20261224.…`）。Android TV 安装包的 `versionName` 可能带 `-tv` 后缀，属正常现象。
2. **安装包类型**：常规包（`animated-<版本>-<abi>.apk`，minSdk 27）还是 `legacy` 兼容包（Android 6.0–8.0，minSdk 23）。
3. **设备与系统**：电视/盒子型号、Android 版本（如 Android 6.0.1 API 23）、系统 ABI（`armeabi-v7a` 或 `arm64-v8a`）。**注意**：芯片是 64 位不代表系统是 64 位，很多盒子系统是 32 位。
4. **复现步骤**：按 1 → 2 → 3 写，越具体越好；概率性问题注明出现频率。
5. **预期结果 vs 实际结果**。
6. **日志（强烈建议）**：「设置 → 关于 → 日志」分享 `app.log`，拖拽上传到 Issue，并注明问题发生的大致时间（精确到分钟，例如 `22:35` 左右）。
   - **隐私红线**：上传前确认日志没有包含 GitHub Token（`ghp_` / `github_pat_`）、Bangumi Token、网盘 Cookie 等敏感凭据；CI 下载用的 GitHub Token 只用于向 GitHub 拉取私有/限流 artifact，**绝不贴进 Issue 正文**。
7. **截图 / 录屏**：TV 上可用遥控器或 ADB 截图，直接拖进 Issue 编辑框上传（不要把大体积二进制截图提交进 Git 仓库）。

---

## 4. 各场景提交速查

| 场景 | 选模板 | 关键检查点 |
|---|---|---|
| 应用内更新报错 / 下完装不上 | Bug 报告 | 当前版本号、目标版本号、错误提示截图、是正式版通道还是每日构建通道、是否填了 GitHub Token |
| Android 6 播放/界面异常 | Bug 报告 | 必须确认装的是 `-legacy-` APK（装常规包会直接报 `INSTALL_FAILED_OLDER_SDK`） |
| CI 测试包问题 | Bug 报告 | 写明完整 CI 版本号（含 `alpha日期.runId`），以及对应 Actions Run 编号或 commit |
| 提新功能建议 | 新特性与建议 | 说明使用场景（电视遥控器操作不便点）、期望交互、为什么现有功能不满足 |
| 数据源解析/播放问题 | 先查 FAQ，再决定提 Bug | 单个数据源失效、网址变更属于运营维护问题，附具体番名/集数与报错信息；不要在标题里只写「某某源挂了」 |

---

## 5. 首批建议 Issue 清单（按当前仓库现状整理）

以下是结合当前代码与发布现状梳理出的真实待办，可直接用 GitHub Web 或 API 提交（标题、标签、类型均已对齐仓库配置）：

### Issue 1（Bug · 高）
- **标题**：`[Android 6] 磁力/BT 播放缺少 API 23 原生库符号而不可用`
- **Labels**：`bug`
- **正文**：
  ```markdown
  ### 问题描述
  在 Android 6.0（API 23）设备上使用 `-legacy-` 兼容包时，BT / 磁力播放不可用（README 兼容性说明已列为已知限制）。原因是 anitorrent / libtorrent 原生库按更高系统版本编译，在 API 23 上缺少系统符号。

  ### 期望
  重新用 Android NDK r25+（支持 API 23）编译 `anitorrent` 的 Android 原生库（armeabi-v7a / arm64-v8a），并在 Android 6.0 真机验证磁力添加、边下边播与后台保活。

  ### 环境
  - 版本：1.0.2 legacy 包
  - 系统：Android 6.0（API 23）
  ```

### Issue 2（Feature · 中）
- **标题**：`[Update] 应用内 CI 更新支持未填 Token 时的手动浏览器下载引导`
- **Labels**：`enhancement`
- **正文**：
  ```markdown
  ### 建议内容
  当前 CI Actions artifact 下载接口需要 GitHub Token（匿名请求会 401）。现在未填 Token 时会弹出 Token 输入框，但很多电视用户没有 GitHub 账号或 token 会过期。

  建议：
  1. 在 Token 弹窗增加「去 Actions 页面手动下载」按钮（跳转本次 CI Run 页面 `https://github.com/AsukaYaka/animated-waddle/actions/runs/<runId>`）。
  2. 或发布时额外提供一个免登录可下载的测试 tag / Release prerelease（可选），降低普通用户尝鲜 CI 包的门槛。

  ### 当前版本
  1.0.2（每日构建通道）
  ```

### Issue 3（Feature · 中）
- **标题**：`[Update] 普通设备在只有 legacy 包时的更新包选择策略确认`
- **Labels**：`enhancement`
- **正文**：
  ```markdown
  ### 背景
  当前 `pickInstallableApks` 对非 legacy 设备只挑不带 `-legacy-` 的常规包。而 CI 测试包为了同时覆盖 Android 6 只构建了 `-legacy-` 系列 APK，因此在「每日构建」通道下，Android 8.1+ 的设备不会被提示安装 CI 包。

  ### 建议
  确认这是设计使然（避免老包覆盖新设备）还是限制过严。若希望 CI 包覆盖全版本 Android TV，可以：
  - CI 同时出常规（minSdk 27）与 legacy（minSdk 23）两组 APK；或
  - 明确在 README 与应用内说明：CI 每日构建主要面向 Android 6.0–8.0 测试设备，常规设备请下载 Release 或手动侧载 CI 的 legacy 包（Android 8.1+ 同样能运行 legacy 包）。

  ### 当前版本
  1.0.2
  ```

> 提交方式建议：维护者确认上述条目仍符合规划后，用仓库配置的 GitHub 凭据调用 `POST /repos/AsukaYaka/animated-waddle/issues` 一次性创建（`title`、`body`、`labels` 字段；`type` 可传 `"Bug"` 或 `"Feature"`）。本次任务未擅自创建非本次修复范围内的历史遗留 Issue，只在本文件给出可直接提交的成稿；若用户需要，也可一键代发。

---

## 6. 关闭与维护规则

- 修复合并后在 commit message 或 PR 描述写 `Fixes #<编号>` 自动关闭。
- 无法复现的 Issue 先评论索要「完整版本号 + 日志 + 发生时间」，7–14 天无补充标记 `invalid` 或关闭。
- 重复问题评论原 Issue 链接并打 `duplicate` 后关闭。
