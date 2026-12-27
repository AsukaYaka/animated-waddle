// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.tools.update

import io.ktor.http.URLProtocol
import io.ktor.http.Url

/** GitHub API digest values have a mandatory algorithm prefix. Store the normalized hex only. */
internal fun githubSha256(digest: String?): String? =
    digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.takeIf(::isSha256)?.lowercase()

internal fun isSha256(value: String?): Boolean =
    value != null && value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

internal fun Url.isGitHubApi(): Boolean =
    protocol == URLProtocol.HTTPS && host == "api.github.com" && port == 443 && user == null && password == null
