/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.ui.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.him188.ani.utils.io.SystemPath
import me.him188.ani.utils.io.toFile
import java.io.File
import java.util.zip.ZipFile

internal actual suspend fun extractApkFromArtifact(archive: SystemPath, target: SystemPath): Unit =
    withContext(Dispatchers.IO) {
        ZipFile(archive.toFile()).use { zip ->
            val entries = zip.entries().toList().filter { !it.isDirectory && it.name.endsWith(".apk") }
            require(entries.size == 1) { "CI artifact must contain exactly one APK" }
            val entry = entries.single()
            require(File(entry.name).name == entry.name) { "Unexpected nested APK path" }
            zip.getInputStream(entry).use { input ->
                target.toFile().outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
        }
    }
