// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.ktor

import io.ktor.http.URLProtocol

private val secureServices = setOf(
    "github.com", "githubusercontent.com", "jsdelivr.net", "bgm.tv", "bangumi.tv",
    "chii.in", "themoviedb.org", "dandanplay.net", "dandanplay.com",
)

internal fun requireSecureServiceTransport(protocol: URLProtocol, host: String) {
    if (protocol != URLProtocol.HTTP && protocol != URLProtocol.WS) return
    val name = host.lowercase().trimEnd('.')
    require(secureServices.none { name == it || name.endsWith(".$it") }) { "HTTPS required for $name" }
}
