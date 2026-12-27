/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.mediasource.rule

import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.data.repository.media.SelectorMediaSourceEpisodeCacheRepository
import me.him188.ani.app.domain.media.TestMediaList
import me.him188.ani.app.domain.media.resolver.MediaResolutionException
import me.him188.ani.app.domain.mediasource.web.InMemoryWebSearchSessionCacheDao
import me.him188.ani.datasources.api.matcher.WebVideoDirectResolver
import me.him188.ani.datasources.api.matcher.WebVideoMatcherContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

class CycaniLoginTest {
    @Test
    fun onlyProtectedProfileConfirmsLogin() {
        val title = "个人主页 - 次元城动画"
        val origin = "https://www.cycani.org"
        assertTrue(CycaniLogin.trusted("$origin/login?redirect=%2Fuser"))
        assertEquals(SiteLoginState.SignedOut, CycaniLogin.classify("$origin/login?redirect=%2Fuser", title))
        assertEquals(SiteLoginState.Unchecked, CycaniLogin.classify("$origin/user", "正在确认登录状态"))
        assertEquals(SiteLoginState.Unchecked, CycaniLogin.classify("$origin/user/settings", title))
        assertEquals(SiteLoginState.Ready, CycaniLogin.classify("$origin/user/?tab=1#info", title))
        for (url in listOf(null, "http://www.cycani.org/user", "$origin.example/user", "$origin@example.org/user", "file:///user")) {
            assertFalse(CycaniLogin.trusted(url))
            assertEquals(SiteLoginState.Unchecked, CycaniLogin.classify(url, title))
        }
    }

    @Test
    fun noBackgroundChecksBeforeLoginOrAfterExpiry() = runTest {
        var calls = 0
        val gate = SiteLoginGate()
        gate.install(false) { if (++calls == 1) SiteLoginState.Ready else SiteLoginState.SignedOut }
        assertEquals(SiteLoginState.SignedOut, gate.verify())
        assertEquals(0, calls)
        assertEquals(SiteLoginState.Ready, gate.verify(interactive = true))
        assertEquals(SiteLoginState.SignedOut, gate.verify())
        assertEquals(SiteLoginState.SignedOut, gate.verify())
        assertEquals(2, calls)
    }

    @Test
    fun restoredLoginRequiresVerificationAndRecoversFromOutage() = runTest {
        val gate = SiteLoginGate()
        var calls = 0
        gate.install(true) {
            when (++calls) {
                1 -> error("Cannot open system WebView")
                2 -> SiteLoginState.Unchecked
                3 -> SiteLoginState.Ready
                else -> throw CancellationException()
            }
        }
        assertEquals(SiteLoginState.Unchecked, gate.state.value)
        assertEquals(SiteLoginState.Unavailable, gate.verify())
        assertEquals(SiteLoginState.Unavailable, gate.verify())
        assertEquals(SiteLoginState.Ready, gate.verify())
        assertFailsWith<CancellationException> { gate.verify() }
        assertEquals(SiteLoginState.Ready, gate.state.value)
    }

    @Test
    fun guestCannotSearchOrResolveSavedEpisodes() = runTest {
        var calls = 0
        val source = createTestRuleMediaSource(
            MockEngine {
                calls++
                error("Unexpected network access")
            },
            SelectorMediaSourceEpisodeCacheRepository(InMemoryWebSearchSessionCacheDao(), flowOf(1.hours)),
            backgroundScope,
            baseUrl = "https://www.cycani.org/",
        )
        try {
            assertTrue(CycaniLogin.required(source))
            assertFalse(source.supportsBrowsing)
            assertTrue(source.searchSubjects("example").isEmpty())
            assertFailsWith<MediaResolutionException> {
                (source.matcher as WebVideoDirectResolver).resolveDirectly(
                    "https://www.cycani.org/anime/1/play/1",
                    WebVideoMatcherContext(TestMediaList.first()),
                )
            }
            assertEquals(0, calls)
        } finally {
            source.close()
        }
    }
}
