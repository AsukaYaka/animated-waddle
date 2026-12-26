/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.data.persistent

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DataStoreJsonReaderTest {
    private val serializer = JsonObject.serializer().asDataStoreSerializer({ buildJsonObject {} })

    @Test
    fun largeSourceListSurvivesDataStoreRoundTrip() = runBlocking {
        // 不同长度让 16 Ki 字符的缓冲区边界分别落在键、值及多字节文本附近。
        for (length in listOf(80, 550, 780, 1000)) {
            val original = buildJsonObject {
                putJsonArray("instances") {
                    repeat(32) { i ->
                        addJsonObject {
                            put("instanceId", "source-$i")
                            put("isEnabled", i % 2 == 0)
                            putJsonObject("config") {
                                putJsonObject("serializedArguments") {
                                    put("name", "测试数据源 $i")
                                    put("selector", "a".repeat(length))
                                    put("title", "第${i}集 🍿")
                                }
                            }
                        }
                    }
                }
            }
            val output = ByteArrayOutputStream()
            serializer.writeTo(original, output)
            val bytes = output.toByteArray()
            assertEquals(original, serializer.readFrom(bytes.inputStream()), "selector length $length")
            // JVM 测试也覆盖 Android 6 的读取路径。
            val api23 = DataStoreJson.decodeDataStoreValue(JsonObject.serializer(), bytes.inputStream(), androidSdk = 23)
            assertEquals(original, api23, "API 23 selector length $length")
        }
    }

    @Test
    fun malformedJsonIsReportedAsCorruption() = runBlocking<Unit> {
        assertFailsWith<CorruptionException> {
            serializer.readFrom("""{"instances":[""".byteInputStream())
        }
    }

    @Test
    fun readFailureDoesNotResetSavedData() = runBlocking {
        val failure = IOException("read interrupted")
        val input = object : InputStream() {
            override fun read(): Int = throw failure
        }
        assertSame(failure, assertFailsWith<IOException> { serializer.readFrom(input) })
    }
}
