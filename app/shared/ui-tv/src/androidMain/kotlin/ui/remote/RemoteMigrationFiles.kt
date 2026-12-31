/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package me.him188.ani.app.ui.remote

import me.him188.ani.app.ui.foundation.lan.LanHttpResponse
import java.io.File

/** A database snapshot belongs to its response, including HEAD and failed header writes. */
internal fun migrationDatabaseResponse(file: File): LanHttpResponse = LanHttpResponse(
    200, "OK", "application/octet-stream", file.length(), onFinish = { file.delete() },
) { output ->
    file.inputStream().use { it.copyTo(output, 64 * 1024) }
}
