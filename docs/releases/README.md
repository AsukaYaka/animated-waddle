# Release 更新日志说明

正式 Release 由 `vMAJOR.MINOR.PATCH` 标签触发 `.github/workflows/release.yml` 构建并发布。

发布时，`scripts/generate-release-notes.py` 自动生成 Release 更新日志（正文）：

1. **手动精修说明（可选）**：若本目录存在 `<tag>.md`（例如 `docs/releases/v1.0.3.md`），其内容作为「## 本次更新」正文（文件内没有二级标题时会自动补 `## 本次更新`），并在下方附上自动汇总的提交记录。推荐在正式发版前写好评测过的新功能与已知问题。
2. **自动生成（默认）**：优先使用 GitHub `releases/generate-notes` 汇总自上一个正式版以来的 PR 与贡献者变更；接口失败时回退到 `git log <上一正式版tag>..HEAD --no-merges` 的提交列表。
3. **下载区**：自动附上对应版本 `animated-<版本>-*.apk` 与 `animated-<版本>-legacy-*.apk` 的 GitHub 下载链接表，方便浏览器直接下载。
4. **应用内显示**：正文包含 `## 本次更新` 小节，应用内「设置 → 软件更新」的更新详情会从该标题开始展示更新内容。

发布命令示例：

```bash
git tag v1.0.3
git push origin v1.0.3
```

如果 Release 因重跑或手动编辑已存在，工作流也会用最新生成的 `release-notes.md` 更新其标题与正文后再上传 APK。
