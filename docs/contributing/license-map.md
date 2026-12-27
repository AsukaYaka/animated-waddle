# Animated 许可范围

[Animeko](https://github.com/open-ani/animeko) → [Izuko TV](https://github.com/GrahamZen/izuko-tv) → [Animated](https://github.com/AsukaYaka/animated-waddle)。当前同步基线见 [`.upstream-base`](../../.upstream-base)。

| 文件或范围 | 许可依据 |
|---|---|
| 上游应用及其衍生修改、集成到应用的代码和相应测试 | 保留上游版权及 [AGPL-3.0](../../LICENSE.txt) 声明。带 `AGPL-3.0-only` 标识的文件按该标识处理 |
| 维护者独立编写并明确标有 `LicenseRef-MITNC-1.1` 的辅助脚本 | [MITNC-1.1](../../LICENSE)。该许可证含额外限制，属于源码可见许可 |
| 第三方依赖、原生库、图片、字体与其他资源 | 分别遵守各自的许可、版权和来源说明。原生库还可查看对应的 Maven POM |

当前带有 MITNC-1.1 标识的脚本如下。

- `scripts/android-tv-ci.sh`、`scripts/android-tv-tests.py`、`scripts/verify-tv-apks.sh`
- `scripts/dandanplay-ci.py`、`scripts/generate-release-notes.py`、`scripts/test_lists_branch.py`
- `torrent/anitorrent/native/android6compat/build.py`

本表用于定位已有声明，不改变上游或第三方授予的权利。仅凭文件新增时间、所在目录或提交者无法确定权属。对无单独声明的内容或将辅助脚本与应用一并再分发的许可兼容性有疑问时，请核对文件历史和对应权利人的授权。
