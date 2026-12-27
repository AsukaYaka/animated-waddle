// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.domain.tvremote

/** Numeric, canonical LAN addresses. A console link never triggers a DNS lookup. */
object TvConsoleAddress {
    private val hostPort = Regex("""([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3}):([0-9]{1,5})""")

    fun isPrivate(host: String): Boolean {
        val match = hostPort.matchEntire(host) ?: return false
        val parts = match.groupValues.drop(1)
        if (parts.any { it.length > 1 && it.startsWith('0') }) return false
        val (a, b, c, d, port) = parts.map { it.toInt() }
        if (c > 255 || d > 255 || b > 255 || port !in 1..65535) return false
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }
}
