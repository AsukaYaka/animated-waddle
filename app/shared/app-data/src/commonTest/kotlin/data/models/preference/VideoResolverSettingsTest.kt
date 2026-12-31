/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.data.models.preference

import me.him188.ani.app.domain.media.resolver.WebViewVideoExtractor
import me.him188.ani.datasources.api.matcher.WebVideoMatcher
import me.him188.ani.datasources.api.matcher.sniffTimeoutMillis
import kotlin.test.Test
import kotlin.test.assertEquals

class VideoResolverSettingsTest {
    @Test
    fun `default timeout is 20 seconds`() {
        assertEquals(20, VideoResolverSettings.Default.effectiveResourceExtractionTimeoutSeconds)
        assertEquals(20_000L, VideoResolverSettings.Default.effectiveResourceExtractionTimeoutMillis)
    }

    @Test
    fun `explicit short and extended timeouts reach the extractor`() {
        assertEquals(VideoResolverSettings.Default.effectiveResourceExtractionTimeoutMillis, WebViewVideoExtractor.DEFAULT_TIMEOUT)
        for (seconds in listOf(3, 5, 8, 10, 15, 20, 30, 45, 60)) {
            val timeout = VideoResolverSettings(resourceExtractionTimeoutSeconds = seconds).effectiveResourceExtractionTimeoutMillis
            assertEquals(seconds * 1_000L, emptyList<WebVideoMatcher>().sniffTimeoutMillis(timeout))
        }
    }

    @Test
    fun `invalid timeout falls back to default`() {
        val settings = VideoResolverSettings(resourceExtractionTimeoutSeconds = 9)

        assertEquals(20, settings.effectiveResourceExtractionTimeoutSeconds)
        assertEquals(20_000L, settings.effectiveResourceExtractionTimeoutMillis)
    }
}
