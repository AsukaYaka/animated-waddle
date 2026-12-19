# Bangumi 线路诊断记录（Android 6 电视）

2026-12-19 在电视 `192.168.3.11`（Xiaomi MiTV4-ANSM0，Android 6.0.1，包
`io.github.grahamzen.anime.tv.debug2`，`versionName=1.0.0-dev-tv`）上实测 Bangumi 连接。

## 现象

电视打开 Bangumi 相关内容很慢，请求经常超时；应用日志里反复出现：

- `Bangumi: retrying api.bgm.tv on bangumi.lat` / `on bangumi.vip`
- `GET https://next.bangumi.vip/p1/subjects/... : IO_EXCEPTION (All bangumi endpoints failed ... Tried: bgm.lat, bangumi.lat, bangumi.vip) in 1m 39s`
- 单个 API 请求失败耗时 59 秒 ~ 1 分 39 秒，`/me` 10 秒取消。

## 电视当前设置

`files/datastore/preferences.preferences_pb` 解出：

- `routes = {origin:false, custom:false, ech:false, mirrors:true}`
- `allowCredentialsViaMirror = true`
- 镜像缓存：`["bgm.lat", "bangumi.lat", "bangumi.vip"]`

即电视只剩镜像线路，官方与 ECH 都关闭。

## 实测

### DNS（电视本地 DNS）

旧镜像域名被污染，解析到不通的地址：

| 域名 | 电视解析结果 |
|---|---|
| `api.bgm.tv` | `128.242.240.157` / `157.240.11.40`（Facebook 段） |
| `next.bgm.tv` | `108.160.169.185` / `74.86.118.24` |
| `bangumi.lat` | `31.13.112.9` / `199.59.149.202` |
| `bangumi.vip` | `128.242.240.61` / `104.244.43.35` |
| `api.bangumi.lat` | `202.160.130.118` / `124.11.210.175` |
| `api.bangumi.vip` | `185.60.216.36` / `173.236.182.137` |

`agm.lat` 族解析正常：

| 域名 | 电视解析结果 |
|---|---|
| `agm.lat` | `172.64.148.47` |
| `api.agm.lat` / `lain.agm.lat` | `104.18.39.209` |
| `next.agm.lat` | `172.64.148.47` |

### TCP 443

从电视用 `nc -w 4 IP 443` 测试：

- 旧镜像 IP（`124.11.210.175`、`173.236.182.137`、`199.96.58.157` 等）：全部 rc=1（立即拒绝或超时）。
- ECH 清单里的 Cloudflare 地址：`172.67.134.140`、`104.21.6.61`、`172.67.73.67`、`104.26.8.23`、
  `188.114.97.3`、`104.18.6.137`、`172.66.40.1`、`190.93.244.1`、`141.101.120.1`、`104.24.0.1` 全部 rc=0。
- 新镜像的 Cloudflare IP：`172.64.148.47`、`104.18.39.209` 均 rc=0。
- DoH：`dns.alidns.com`、`doh.360.cn` 均 rc=0。

### 镜像跳转（从本机用正确 SNI 直连 Cloudflare 真 IP 验证）

- `api.bangumi.lat`、`next.bangumi.lat`、`lain.bangumi.lat`、`api.bangumi.vip`、`api.bgm.lat` 全部
  301 到 `*.agm.lat`。
- `api.agm.lat/v0/subjects/1` → 200，返回正确 JSON，封面地址已改写为 `lain.agm.lat`。
- `next.agm.lat/p1/subjects/1` → 200，返回正确 JSON。
- `lain.agm.lat` 图片 → 200。
- 跨域名跳转时 Ktor 会去掉 `Authorization` 头，所以镜像清单应把跳转后的根域名放最前。

### ECH 配置

- 电视上没有任何 ECH / Conscrypt 日志（ECH 线路关闭，未发生握手）。
- 包内 `BangumiEchConfig.BUNDLED` 与当前 DoH 返回的配置不同（Cloudflare 已轮换），开启 ECH 后会触发一次
  `refresh`；`dns.alidns.com` 与 `doh.360.cn` 当前都能返回带 `ech=` 的 HTTPS 记录。
- `dns.google` 在电视上不可达。

### 清单来源

电视日志显示：

```
bangumi-mirrors.json updated from https://testingcf.jsdelivr.net/gh/GrahamZen/izuko-tv@main/bangumi-mirrors.json:
[bgm.lat, bangumi.lat, bangumi.vip]
```

`ani.repository` 默认是 `GrahamZen/izuko-tv`，所以只改本 fork 的 JSON 对电视不生效。

## 改动

- `bangumi-mirrors.json`：`agm.lat` 放最前，`bangumi.lat`、`bangumi.vip` 保留在后（本地缓存里可能还有旧域名地址）。
- `bangumi-ech-addresses.json`：按上游补齐到 12 个 Cloudflare 地址（新增 6 个 IPv4 与 2 个 IPv6）。
- `scripts/android-tv-ci.sh`、`.github/workflows/android-tv-ci.yml`：local.properties 增加
  `ani.repository=AsukaYaka/animated-waddle`，让 Android 6 CI 构建的包拉取本 fork 的清单。
- Kotlin（由 Codex 完成）：镜像线路开启短超时探测；ECH 配置并发查询 DoH 并按清单顺序采用；
  `BangumiEchAddressList.BUNDLED` 补齐 12 个地址；对应测试断言更新。

## 验证限制

- 当前环境没有可用 APK，Gradle 构建被 JetBrains JDK 21 toolchain 阻断（本机只有 Ubuntu OpenJDK），
  上述改动尚未在电视上真机回归。
- 电视当前未运行本应用（前台为 `com.chinasoul.bt`），且 `ech:false`、`origin:false`。
- 真机验证时预期日志：`bangumi-mirrors.json updated from .../gh/AsukaYaka/animated-waddle@main/...`
  以及 `Bangumi endpoint settled on agm.lat`。
