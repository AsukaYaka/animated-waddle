/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.danmaku

import me.him188.ani.app.platform.RemoteAppConfig
import me.him188.ani.app.platform.currentAniBuildConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DandanplayCredentialsTest {
    // 使用 scripts/sealed_text.py 和固定测试数据生成。
    private val bundle = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8:v1.AAECAwQFBgcICQoL." +
            "I2O4f6SLsnfsOLnqwZlWBOfr9FWdCzMZFQ6Bj3kIbtZgft6Qzrg8-QTUUZ7t5FpdmmQT7Demz78S5E96aoaB5ACxVRJuQPvLtztopW9sRd8"

    @Test
    fun opensPythonBundle() {
        val credentials = assertNotNull(DandanplayCredentials.fromBundle(bundle))
        assertEquals("sample-id", credentials.appId)
        assertEquals("sample-secret", credentials.appSecret)
    }

    @Test
    fun rejectsMissingOrCorruptBundle() {
        assertNull(DandanplayCredentials.fromBundle(""))
        assertNull(DandanplayCredentials.fromBundle("invalid:bundle"))
        assertNull(DandanplayCredentials.fromBundle(bundle.dropLast(5)))
    }

    @Test
    fun remoteConfigCannotSupplyOrOverrideApplicationCredentials() {
        val initial = DandanplayCredentials.current()
        val previous = RemoteAppConfig.remote.value
        try {
            RemoteAppConfig.remote.value = mapOf(
                "dandanplay.app.id" to "remote-id",
                "dandanplay.app.secret" to "remote-secret",
            )
            val active = DandanplayCredentials.current()
            assertTrue(active?.appId == initial?.appId && active?.appSecret == initial?.appSecret)
        } finally {
            RemoteAppConfig.remote.value = previous
        }
    }

    @Test
    fun unconfiguredBuildDisablesOfficialProvider() {
        val config = currentAniBuildConfig
        if (config.dandanplayBundle.isEmpty() &&
            (config.dandanplayAppId.isBlank() || config.dandanplayAppSecret.isBlank())
        ) {
            assertNull(DandanplayCredentials.current())
        }
    }
}
