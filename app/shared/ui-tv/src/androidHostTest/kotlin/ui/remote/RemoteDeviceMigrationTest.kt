/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.remote

import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse

/** 换电视: 手机粘过来的旧电视地址整理成控制台根地址. */
class RemoteDeviceMigrationTest {
    @Test
    fun databaseSnapshotIsDeletedWhenTheResponseBodyIsNotRead() {
        val file = File.createTempFile("animated-migration", ".db").apply { writeText("snapshot") }
        try {
            val response = migrationDatabaseResponse(file)
            assertEquals(8L, response.contentLength)
            response.close()
            response.close()
            assertFalse(file.exists())
        } finally {
            file.delete()
        }
    }

    @Test
    fun databaseSnapshotIsDeletedAfterStreaming() {
        val file = File.createTempFile("animated-migration", ".db").apply { writeText("snapshot") }
        try {
            val output = ByteArrayOutputStream()
            migrationDatabaseResponse(file).use { it.writeBody(output) }
            assertEquals("snapshot", output.toString("UTF-8"))
            assertFalse(file.exists())
        } finally {
            file.delete()
        }
    }

    @Test
    fun `取控制台根地址 去掉标签与多余的路径`() {
        assertEquals(
            "http://192.168.1.10:41892/oldToken456/",
            RemoteDeviceMigration.parseSource("http://192.168.1.10:41892/oldToken456/#settings/maintain"),
        )
        assertEquals(
            "http://192.168.1.10:41892/oldToken456/",
            RemoteDeviceMigration.parseSource("http://192.168.1.10:41892/oldToken456"),
        )
    }

    @Test
    fun `粘的文字里夹着地址也认`() {
        assertEquals(
            "http://10.0.0.5:41892/abc/",
            RemoteDeviceMigration.parseSource("旧电视 http://10.0.0.5:41892/abc/ 复制来的"),
        )
        assertEquals(
            "http://10.0.0.5:41892/abc/",
            RemoteDeviceMigration.parseSource("地址是http://10.0.0.5:41892/abc，记得粘"),
        )
    }

    @Test
    fun `没有 token 或不是地址 不认`() {
        assertNull(RemoteDeviceMigration.parseSource("http://10.0.0.5:41892/"))
        assertNull(RemoteDeviceMigration.parseSource("10.0.0.5:41892"))
        assertNull(RemoteDeviceMigration.parseSource(""))
    }

    @Test
    fun `accepts only canonical private IPv4 console addresses with a port`() {
        for (host in listOf("0.0.0.0:1", "127.0.0.1:123", "169.254.0.1:80", "10.1.2.3", "172.32.1.1:80",
                            "192.168.1.1:65536", "10.1.2.3:0", "10.256.1.1:80", "192.168.01.1:22", "public.example:80")) {
            assertNull(RemoteDeviceMigration.parseSource("http://$host/token/"), host)
        }
        assertNull(RemoteDeviceMigration.parseSource("https://10.1.2.3:8080/token/"))
        assertNull(RemoteDeviceMigration.parseSource("http://10.1.2.3:8080/token%2Fwrong/"))
        assertEquals("http://172.31.1.5:8080/abc/", RemoteDeviceMigration.parseSource("http://172.31.1.5:8080/abc/"))
    }

    @Test
    fun `limits apply before writes with or without a content length and across downloads`() = runTest {
        val budget = MigrationTransfer(4)
        val output = ByteArrayOutputStream()
        for (declared in listOf(5L, -1L)) {
            assertFailsWith<MigrationTransfer.LimitExceeded> { budget.copy(ByteArray(5).inputStream(), output, declared) }
        }
        assertEquals(0, output.size())
        assertEquals(3L, budget.copy(ByteArray(3).inputStream(), output, -1))
        assertFailsWith<MigrationTransfer.LimitExceeded> { budget.copy(ByteArray(2).inputStream(), output, -1) }
        assertEquals(3, output.size())
        assertFailsWith<MigrationTransfer.Truncated> { budget.copy(ByteArray(0).inputStream(), output, 1) }
    }

    @Test
    fun `a long transfer stops before consuming more data`() = runTest {
        val clock = TestTimeSource()
        val budget = MigrationTransfer(4, clock)
        clock += 30.minutes
        assertFailsWith<MigrationTransfer.LimitExceeded> { budget.copy(ByteArray(1).inputStream(), ByteArrayOutputStream(), -1) }
    }
}
