// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.ktor

import io.ktor.http.URLProtocol
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SecureServicesTest {
    @Test
    fun `console and media requests allow HTTP while service requests require TLS`() {
        for (host in listOf("127.0.0.1", "192.168.1.10", "media.example.org")) {
            requireSecureServiceTransport(URLProtocol.HTTP, host)
        }
        for (host in listOf("api.github.com", "BGM.TV.", "api.themoviedb.org", "cdn.jsdelivr.net", "api.dandanplay.net")) {
            assertFailsWith<IllegalArgumentException> { requireSecureServiceTransport(URLProtocol.HTTP, host) }
            assertFailsWith<IllegalArgumentException> { requireSecureServiceTransport(URLProtocol.WS, host) }
            requireSecureServiceTransport(URLProtocol.HTTPS, host)
        }
    }
}
