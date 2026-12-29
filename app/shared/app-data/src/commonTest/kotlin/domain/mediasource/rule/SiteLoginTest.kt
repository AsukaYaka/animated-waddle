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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.data.repository.media.SelectorMediaSourceEpisodeCacheRepository
import me.him188.ani.app.domain.media.TestMediaList
import me.him188.ani.app.domain.media.resolver.MediaResolutionException
import me.him188.ani.app.domain.media.resolver.ResolutionFailures
import me.him188.ani.app.domain.mediasource.web.InMemoryWebSearchSessionCacheDao
import me.him188.ani.datasources.api.matcher.WebVideoDirectResolver
import me.him188.ani.datasources.api.matcher.WebVideoMatcherContext
import me.him188.ani.datasources.api.matcher.WebViewConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class SiteLoginTest {
    private val site = requireNotNull(SiteLogins.forBaseUrl("https://www.cycani.org"))

    @Test
    fun independentSitesKeepSeparateLoginState() = runTest {
        val a = SiteLogin("a", "a.example", "/signin", "/profile", "Account")
        val b = SiteLogin("b", "b.example", "/login", "/user", "Profile")
        a.install(false) { SiteLoginState.Ready }
        b.install(true) { SiteLoginState.Ready }
        assertEquals(SiteLoginState.SignedOut, a.verify())
        assertEquals(SiteLoginState.Ready, b.verify())
        assertEquals(SiteLoginState.Ready, a.verify(interactive = true))
        b.signedOut()
        assertEquals(SiteLoginState.Ready, a.state.value)
        assertEquals(SiteLoginState.SignedOut, b.state.value)
        assertEquals(SiteLoginState.Unchecked, a.classify(b.profileUrl, "Account"))
        assertEquals(SiteLoginState.Ready, a.classify(a.profileUrl, "Account"))
        assertEquals(SiteLoginState.SignedOut, a.classify("https://a.example/signin", null))
        assertFalse(a.trusted("https://b.example/profile"))
    }

    @Test
    fun matchingUsesTheRegisteredOriginOnly() {
        assertEquals("cycani", site.id)
        assertEquals(site, SiteLogins.forBaseUrl("https://WWW.CYCANI.ORG/"))
        assertEquals(site, SiteLogins.forBaseUrl("https://www.cycani.org/"))
        for (url in listOf("https://www.cycani.org.example", "https://www.cycani.org@other.example", "https://example.com", "http://www.cycani.org")) {
            assertEquals(null, SiteLogins.forBaseUrl(url))
        }
    }

    @Test
    fun siteRequestsWindowsChrome() {
        val userAgent = requireNotNull(site.userAgent)
        assertTrue(userAgent.contains("Windows NT 10.0; Win64; x64"))
        assertTrue(userAgent.contains("Chrome/"))
        assertFalse("Android" in userAgent || "Mobile" in userAgent)
        assertEquals(null, SiteLogin("a", "a.example", "/signin", "/profile", "Account").userAgent)
    }

    @Test
    fun onlyProtectedProfileConfirmsLogin() {
        val title = "\u4e2a\u4eba\u4e3b\u9875 - \u6b21\u5143\u57ce\u52a8\u753b"
        val origin = "https://www.cycani.org"
        assertTrue(site.trusted("$origin/login?redirect=%2Fuser"))
        assertEquals(SiteLoginState.SignedOut, site.classify("$origin/login?redirect=%2Fuser", title))
        assertEquals(SiteLoginState.Unchecked, site.classify("$origin/user", "正在确认登录状态"))
        assertEquals(SiteLoginState.Unchecked, site.classify("$origin/user/settings", title))
        assertEquals(SiteLoginState.Ready, site.classify("$origin/user/?tab=1#info", title))
        assertEquals(SiteLoginState.Ready, site.classify("$origin/user", "  " + title.replace(" ", "  ")))
        assertEquals(SiteLoginState.Unchecked, site.classify("$origin/user", "Unrelated page"))
        for (url in listOf(null, "http://www.cycani.org/user", "$origin.example/user", "$origin@example.org/user", "file:///user")) {
            assertFalse(site.trusted(url))
            assertEquals(SiteLoginState.Unchecked, site.classify(url, title))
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
        assertEquals(SiteLoginState.Ready, gate.verify())
        assertEquals(SiteLoginState.SignedOut, gate.verify(interactive = true))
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
        assertFailsWith<CancellationException> { gate.verify(interactive = true) }
        assertEquals(SiteLoginState.Ready, gate.state.value)
    }

    @Test
    fun successfulProbeExpiresAndExplicitSignOutClearsIt() = runTest {
        val clock = TestTimeSource()
        val gate = SiteLoginGate(clock)
        var calls = 0
        gate.install(true) { calls++; SiteLoginState.Ready }
        assertEquals(SiteLoginState.Ready, gate.verify())
        clock += 29.seconds
        assertEquals(SiteLoginState.Ready, gate.verify())
        assertEquals(1, calls)
        clock += 1.seconds
        assertEquals(SiteLoginState.Ready, gate.verify())
        assertEquals(2, calls)
        gate.signedOut()
        assertEquals(SiteLoginState.SignedOut, gate.verify())
        assertEquals(2, calls)
    }

    @Test
    fun concurrentOutageIsProbedOnceAndNextRequestRetries() = runTest {
        val gate = SiteLoginGate()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        gate.install(true) {
            calls++
            release.await()
            SiteLoginState.Unavailable
        }
        val queued = List(3) { async { gate.verify() } }
        yield()
        release.complete(Unit)
        queued.forEach { assertEquals(SiteLoginState.Unavailable, it.await()) }
        assertEquals(1, calls)
        assertEquals(SiteLoginState.Unavailable, gate.verify())
        assertEquals(2, calls)
    }

    @Test
    fun outageIsNotAnEmptySearchOrAMissingVideo() = runTest {
        val source = createTestRuleMediaSource(
            MockEngine { error("Unexpected HTTP call") },
            SelectorMediaSourceEpisodeCacheRepository(InMemoryWebSearchSessionCacheDao(), flowOf(1.hours)),
            backgroundScope,
            baseUrl = "https://www.cycani.org",
        )
        try {
            site.install(true) { SiteLoginState.Unavailable }
            val failure = assertFailsWith<SiteLoginException> { source.searchSubjects("example") }
            assertEquals(SiteLoginState.Unavailable, failure.status)
            val playback = assertFailsWith<MediaResolutionException> {
                (source.matcher as WebVideoDirectResolver).resolveDirectly(
                    "https://www.cycani.org/anime/1/play/1",
                    WebVideoMatcherContext(TestMediaList.first()),
                )
            }
            assertEquals(ResolutionFailures.NETWORK_ERROR, playback.reason)
        } finally {
            site.install(false) { SiteLoginState.Unavailable }
            source.close()
        }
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
            assertTrue(SiteLogins.forSource(source) === site)
            assertEquals(site.userAgent, source.matcher.patchConfig(WebViewConfig.Empty).userAgent)
            assertFalse(source.supportsBrowsing)
            val failure = assertFailsWith<SiteLoginException> { source.searchSubjects("example") }
            assertEquals(SiteLoginState.SignedOut, failure.status)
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
