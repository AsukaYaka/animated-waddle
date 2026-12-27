// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.update

import me.him188.ani.utils.io.SystemPaths
import me.him188.ani.utils.io.createTempDirectory
import me.him188.ani.utils.io.deleteRecursively
import me.him188.ani.utils.io.readBytes
import me.him188.ani.utils.io.resolve
import me.him188.ani.utils.io.writeBytes
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals

class CiArtifactArchiveTest {
    @Test
    fun `extracts the single APK from artifact ZIP`() = runTest {
        val dir = SystemPaths.createTempDirectory("ci-artifact")
        try {
            val content = byteArrayOf(0x50, 0x4B, 3, 4, 1, 2, 3)
            val archive = dir.resolve("artifact.zip")
            val bytes = ByteArrayOutputStream().also { out ->
                ZipOutputStream(out).use { zip ->
                    zip.putNextEntry(ZipEntry("animated-armeabi-v7a.apk"))
                    zip.write(content)
                    zip.closeEntry()
                }
            }.toByteArray()
            archive.writeBytes(bytes)
            val target = dir.resolve("animated-armeabi-v7a.apk")
            extractApkFromArtifact(archive, target)
            assertContentEquals(content, target.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
