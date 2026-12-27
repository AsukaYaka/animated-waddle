// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.remote

import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** Each JSON document has a separate memory limit. Databases share a disk budget for the entire import. */
internal class MigrationTransfer(
    private var remaining: Long = 2L * 1024 * 1024 * 1024,
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    class LimitExceeded : Exception()
    class Truncated : Exception()

    private val start = clock.markNow()

    suspend fun copy(
        source: InputStream,
        destination: OutputStream,
        declaredLength: Long,
        onChunk: (size: Int, done: Long) -> Unit = { _, _ -> },
    ): Long {
        if (declaredLength > remaining) throw LimitExceeded()
        val buffer = ByteArray(64 * 1024)
        var done = 0L
        while (true) {
            coroutineContext.ensureActive()
            if (start.elapsedNow() >= 30.minutes) throw LimitExceeded()
            val count = source.read(buffer)
            if (count < 0) break
            if (count > remaining || (declaredLength >= 0 && done + count > declaredLength)) throw LimitExceeded()
            destination.write(buffer, 0, count)
            remaining -= count
            done += count
            onChunk(count, done)
        }
        if (declaredLength >= 0 && done != declaredLength) throw Truncated()
        return done
    }
}
