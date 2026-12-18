/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.utils.ktor

import okhttp3.OkHttpClient

/**
 * 给不在 Ktor 引擎里的 OkHttpClient.Builder 补随包的根证书. 目前只有 DoH 的 [PublicDns] 用到.
 */
internal expect fun OkHttpClient.Builder.configurePlatformTrust()
