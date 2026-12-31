/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.lan

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LanHttpResponseTest {
    @Test
    fun failedHeadersReleaseTheResponse() {
        var released = 0
        val response = LanHttpResponse(200, "OK", "text/plain", 1, onFinish = { released++ }) { it.write(1) }
        assertFailsWith<IOException> {
            response.writeTo(object : OutputStream() {
                override fun write(value: Int) { throw IOException("disconnected") }
            }, headOnly = false)
        }
        response.close()
        assertEquals(1, released)
    }

    @Test
    fun failedBodyReleasesTheResponse() {
        var released = 0
        val response = LanHttpResponse(200, "OK", "text/plain", 1, onFinish = { released++ }) { throw IOException("disk unavailable") }
        assertFailsWith<IOException> { response.writeTo(ByteArrayOutputStream(), headOnly = false) }
        assertEquals(1, released)
    }

    @Test
    fun headReleasesWithoutWritingTheBody() {
        var released = 0
        var written = 0
        val response = LanHttpResponse(200, "OK", "text/plain", 1, onFinish = { released++ }) { written++ }
        response.writeTo(ByteArrayOutputStream(), headOnly = true)
        assertEquals(0, written)
        assertEquals(1, released)
    }
}
