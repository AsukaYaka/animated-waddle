# 规则源网站登录

电视端支持在同一 HTTPS 网站完成登录的规则源。登录后，网站应允许新的 WebView 访问受保护的个人页。电视的多个用户共享网站会话。同站订阅共用一个入口，开关仍按数据源保存。

## 接入网站

在 [SiteLogin.kt](../../../../app/shared/app-data/src/commonMain/kotlin/domain/mediasource/rule/SiteLogin.kt) 的 `SiteLogins.all` 中增加一项。以下示例域名仅用于说明配置格式。

```kotlin
SiteLogin(
    id = "example",
    host = "video.example",
    loginPath = "/signin",
    profilePath = "/account",
    profileTitle = "My account",
),
```

- `id` 是本机验证记录的键，须唯一且稳定。已有站点的 `id` 不要改动，以免丢失已有设备的验证记录。
- `host` 填小写域名。规则源的 `baseUrl` 填 `https://video.example`，允许末尾斜杠。登录地址由应用内的注册表决定。
- `profilePath` 填登录后可访问的页面路径，`profileTitle` 填该页的准确标题。标题比较会合并连续空白并忽略两端空白。未登录时，网站应跳转到 `loginPath`。判断路径时忽略查询参数、片段和末尾斜杠。跨域认证或登录后没有固定标题的网站需要单独适配。
- 默认用域名显示登录入口，提示在对应网站勾选「保持登录」（如有）。需要专用标题和提示时，在四套 `strings_izuko.xml` 中增加文案，并填写 `title` 和 `hint` 两个资源参数。
- 网站对移动浏览器显示 App 下载页时，可在注册项指定 `userAgent`。登录、后台复验、播放页和匹配到的视频请求共用这个值。未指定的站点沿用原有配置。

## Android 6 证书

API 23 的 WebView 从主进程默认的 `TrustManagerFactory` 获取系统信任管理器。应用在首次创建 WebView 前为默认信任库补齐随包的 ISRG 和 SSL.com 根证书。显式传入的证书库保持独立，证书错误由 WebView 默认拒绝。API 24 起使用 `network_security_config.xml`。

## 状态与验证

`AndroidSiteLogins` 串行创建后台验证窗口。同站并发调用共用一次验证。成功结果按单调时钟保留 30 秒，网络失败仅由已排队的请求共享。首次登录、播放接口要求登录和重启后都需要用新的 WebView 确认个人页，只有 `Ready` 才能搜索、浏览和解析播放地址。确认退出时只暂停对应网站，网络异常时下次使用可重试。网页控制台显示待登录网站，登录操作在电视上完成。

在 `SiteLoginTest` 中补充站点的 URL 和标题样例。Actions 运行该套件和 `RuleMediaSourceLoginRequiredTest`。真机验收时检查同站多源、跨站状态隔离、重启后重新验证、退出登录以及离线恢复。
