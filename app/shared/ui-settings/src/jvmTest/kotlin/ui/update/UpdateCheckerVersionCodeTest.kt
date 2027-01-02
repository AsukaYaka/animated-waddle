// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.data.network.protocol.ReleaseClass
import me.him188.ani.utils.ktor.asScopedHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class UpdateCheckerVersionCodeTest {
    private fun published(version: String, code: Long?) = """{
        "tag_name":"v$version","prerelease":${'-' in version},
        "body":"${code?.let { "<!-- animated-android-version-code: $it -->" }.orEmpty()}",
        "assets":[{"name":"animated-$version-legacy-universal.apk",
        "browser_download_url":"https://example.test/animated-$version-legacy-universal.apk",
        "digest":"sha256:${"a".repeat(64)}"}]
    }"""

    private suspend fun check(vararg releases: String): NewVersion? {
        val client = HttpClient(MockEngine { request ->
            assertEquals("api.github.com", request.url.host)
            respond(releases.joinToString(",", "[", "]"))
        }) { install(HttpTimeout) }
        try {
            return UpdateChecker(client.asScopedHttpClient()) { listOf(it) }.checkLatestVersion(
                ReleaseClass.BETA, currentVersion = "1.0.6-tv", currentVersionCode = 200,
            )
        } finally {
            client.close()
        }
    }

    @Test
    fun betaChannelSkipsDowngradeAndReturnsNewerStablePatch() = runTest {
        assertEquals("1.0.7", check(published("1.1.0-beta.1", 100), published("1.0.7", 201))?.name)
    }

    @Test
    fun betaChannelDoesNotOfferAnyOlderBuild() = runTest {
        assertNull(check(published("1.1.0-beta.1", 100)))
    }

    @Test
    fun unknownMetadataDoesNotBecomeNoUpdates() = runTest {
        assertFailsWith<AndroidReleaseMetadataException> { check(published("1.1.0-beta.1", null)) }
    }
}
