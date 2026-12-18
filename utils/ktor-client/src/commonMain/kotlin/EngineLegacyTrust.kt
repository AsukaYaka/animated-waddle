/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.utils.ktor

import io.ktor.client.HttpClientConfig

/**
 * 让当前平台的 Ktor 客户端使用系统根证书之外随包带的根证书.
 *
 * 只有 Android 6 (API 23) 需要这样做: 从 Android 7.0 起 network_security_config 已经带了同样的根.
 */
expect fun HttpClientConfig<*>.engineLegacyTrust()
