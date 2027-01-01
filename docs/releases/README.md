# Release 更新日志说明

在 Actions 中从 `main` 手动运行 [Animated Release](../../.github/workflows/release.yml)。预发布选择 `prerelease` 并填写 `X.Y.Z-beta.N`，正式发布选择 `stable` 并填写 `X.Y.Z`。工作流校验版本、运行回归测试并构建四个 Android 6 兼容 APK，全部通过后创建标签和 Release。预发布保留现有 Latest。

发布时，`scripts/generate-release-notes.py` 自动生成 Release 更新日志（正文）：

1. **手动精修说明（可选）**：若本目录存在 `<tag>.md`（例如 `docs/releases/v1.0.3.md`），其内容作为「## 本次更新」正文（文件内没有二级标题时会自动补 `## 本次更新`），并在下方附上自动汇总的提交记录。推荐在正式发版前写好评测过的新功能与已知问题。
2. **自动生成（默认）**：优先使用 GitHub `releases/generate-notes` 汇总自上一个正式版以来的 PR 与贡献者变更；接口失败时回退到 `git log <上一正式版tag>..HEAD --no-merges` 的提交列表。
3. **下载区**：自动附上对应版本 `animated-<版本>-legacy-*.apk` 的 GitHub 下载链接表，方便浏览器直接下载。
4. **应用内显示**：正文包含 `## 本次更新` 小节，应用内「设置 → 软件更新」的更新详情会从该标题开始展示更新内容。
5. **Android 覆盖安装**：正文保留 `<!-- animated-android-version-code: 数字 -->` 元数据，数值来自本次构建并通过四个 APK 的清单校验。客户端据此跳过版本码较低的跨渠道候选，支持较高系列 Beta 与较低系列正式补丁并行发布。

已有同名 Release 或草稿时，工作流会停止。只有指向本次提交的同名标签可复用。签名和安装迁移见[打包说明](../contributing/building.md#android-tv-构建与签名)。
