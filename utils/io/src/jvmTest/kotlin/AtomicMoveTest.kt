// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.io

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class AtomicMoveTest {
    @Test
    fun `failed directory move never merges or overwrites existing entries`() = inTempDir {
        val source = resolve("incoming")
        val target = resolve("current")
        source.createDirectories()
        target.createDirectories()
        source.resolve("index").writeText("new")
        target.resolve("index").writeText("old")

        assertFailsWith<IOException> { source.moveTo(target) }
        assertFailsWith<IOException> { source.renameWithoutNio(target.path) }
        assertEquals("old", target.resolve("index").readText())
        assertEquals("new", source.resolve("index").readText())
    }

    @Test
    fun `legacy rename preserves file on failure and publishes a complete replacement`() = inTempDir {
        val temp = resolve("data.tmp")
        val target = resolve("data")
        target.writeText("old")
        assertFailsWith<IOException> { temp.renameWithoutNio(target.path) }
        assertEquals("old", target.readText())

        temp.writeText("new")
        temp.renameWithoutNio(target.path)
        assertFalse(temp.exists())
        assertEquals("new", target.readText())
        target.renameWithoutNio(target.path)
        assertEquals("new", target.readText())
    }

    private fun inTempDir(test: SystemPath.() -> Unit) {
        val dir = SystemPaths.createTempDirectory("atomic-move")
        try {
            dir.test()
        } finally {
            dir.deleteRecursively()
        }
    }
}
